package com.naturalist.library;

import com.naturalist.authority.Citation;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyChanged;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.cache.CacheName;
import com.naturalist.cache.SnapshotCache;
import com.naturalist.clades.CladeInfo;
import com.naturalist.clades.CladeName;
import com.naturalist.clades.CladeQuery;
import com.naturalist.clades.CladeReference;
import com.naturalist.clades.CladesChanged;
import com.naturalist.data.Pages;
import com.naturalist.events.DomainEvents;
import com.naturalist.fieldnotes.Description;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Library's tree-of-life port, implemented here in clades-core: the clades domain's bookmarks and between-rungs clades
 * overlaid on EOL's lineages. It sits in library's package, in this module, because clades-core already reads
 * library's {@code CitationQuery}, so library-core cannot read clades (Pat's ruling, 2026-12-08), and because the test
 * graph finds a port's implementation in the port's own package.
 * <p>
 * The tree is a {@link SnapshotCache} of a {@link CladeForest}, structure only, built from two reads however many
 * clades (every clade, and the lineages of their anchor nodes) and built again when the clades change
 * ({@link CladesChanged}) or EOL's tree does ({@link EolHierarchyChanged}); how the build, the swap, the events and the
 * retry of a failed first build work is {@code SnapshotCache}'s. Each port call reads the snapshot once and answers
 * from it. The clades
 * and lineages a build reads are its own to judge (J4): an invalid one is counted at WARN and left out, and so is a
 * clade whose anchor node EOL lacks, which then stands alone.
 * <p>
 * References are not in the snapshot: a clade's page ({@link #getByName}) reads those of every step it shows in one
 * batched read, and the library citations they name in one more, so they are never stale and each shows its title. A trail ({@link #ancestry}), an {@link #outline} and an {@link #outlineOf} are structure only, carry
 * none and read nothing.
 */
@DomainService
class TreeOfLifeQueryImpl implements TreeOfLifeQuery {

    private static final Observer observer = Observer.forClass(TreeOfLifeQueryImpl.class);

    /** One page holds the whole curated set (32 clades today). */
    private static final Integer PAGE_SIZE = 1000;

    /** The name of the empty tree's one node: EOL's root, where every trail starts. */
    static final CladeName LIFE = CladeName.of("life");

    private final CladeQuery cladeQuery;
    private final EolHierarchyQuery eolHierarchyQuery;
    private final CitationQuery citationQuery;

    private final SnapshotCache<CladeForest> tree;

    TreeOfLifeQueryImpl(CladeQuery cladeQuery, EolHierarchyQuery eolHierarchyQuery, CitationQuery citationQuery,
                        DomainEvents events) {
        this.cladeQuery = Objects.requireNonNull(cladeQuery, "cladeQuery");
        this.eolHierarchyQuery = Objects.requireNonNull(eolHierarchyQuery, "eolHierarchyQuery");
        this.citationQuery = Objects.requireNonNull(citationQuery, "citationQuery");
        Objects.requireNonNull(events, "events");
        this.tree = SnapshotCache.start(CacheName.of("tree-of-life"), TreeOfLifeQueryImpl.class, CladeForest.empty(),
                this::rebuild, CladeForest::size, events,
                List.of(CladesChanged.class, EolHierarchyChanged.class));
    }

    /** The one retry of a failed first build; see {@link SnapshotCache#retryFirstBuild()}. */
    void retryFirstBuild() {
        tree.retryFirstBuild();
    }

    /** True while the retry of a failed first build waits to run. */
    boolean retryPending() {
        return tree.retryPending();
    }

    @Override
    public Optional<CladeView> getByName(CladeName name) {
        MethodObserver methodObserver = observer.forMethod("getByName");
        methodObserver.arguments(i -> i.entityName(name, "name")).throwWhenInvalid();
        return view(name, snapshot(methodObserver), shown -> references(methodObserver, shown));
    }

    @Override
    public Optional<CladeView> outline(CladeName name) {
        MethodObserver methodObserver = observer.forMethod("outline");
        methodObserver.arguments(i -> i.entityName(name, "name")).throwWhenInvalid();
        return view(name, snapshot(methodObserver), shown -> Map.of());
    }

    /**
     * The view of the clade named {@code name} in {@code forest}, its steps dressed with the citations
     * {@code referencesOf} answers for the names of every step it shows (one call); empty for an unknown name.
     */
    private static Optional<CladeView> view(CladeName name, CladeForest forest,
                                            Function<Set<CladeName>, Map<CladeName, List<Citation>>> referencesOf) {
        Optional<CladeInfo> found = forest.clade(name);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        List<CladeStep> trail = forest.trail(name);
        Map<CladeName, List<CladeInfo>> narrowerClades = new LinkedHashMap<>();
        trail.stream()
                .map(CladeStep::name)
                .filter(Objects::nonNull)
                .forEach(stepName -> narrowerClades.put(stepName, forest.children(stepName)));
        Set<CladeName> shown = Stream.concat(
                trail.stream().map(CladeStep::name).filter(Objects::nonNull),
                narrowerClades.values().stream().flatMap(List::stream).map(CladeInfo::name))
                .collect(Collectors.toSet());
        Map<CladeName, List<Citation>> references = referencesOf.apply(shown);
        Map<CladeName, List<CladeStep>> narrower = new LinkedHashMap<>();
        narrowerClades.forEach((stepName, clades) -> narrower.put(stepName, described(forest, clades, references)));
        return Optional.of(new CladeView(
                dressed(trail.getLast(), found.get().description(), references),
                trail.subList(0, trail.size() - 1).stream().map(step -> dressed(step, null, references)).toList(),
                narrower.getOrDefault(name, List.of()),
                Collections.unmodifiableMap(narrower)));
    }

    @Override
    public CladeView outlineOf(EolLineage lineage) {
        MethodObserver methodObserver = observer.forMethod("outlineOf");
        methodObserver.arguments(i -> i.readModel(lineage, "lineage")).throwWhenInvalid();
        CladeForest forest = snapshot(methodObserver);
        List<CladeStep> trail = forest.trailThrough(lineage);
        Map<CladeName, List<CladeStep>> narrower = new LinkedHashMap<>();
        trail.stream()
                .map(CladeStep::name)
                .filter(Objects::nonNull)
                .forEach(stepName -> narrower.put(stepName, described(forest, forest.children(stepName), Map.of())));
        CladeStep subject = trail.getLast();
        return new CladeView(
                subject,
                trail.subList(0, trail.size() - 1),
                subject.name() == null ? List.of() : narrower.getOrDefault(subject.name(), List.of()),
                Collections.unmodifiableMap(narrower));
    }

    @Override
    public List<CladeStep> ancestry(CladeName name) {
        MethodObserver methodObserver = observer.forMethod("ancestry");
        methodObserver.arguments(i -> i.entityName(name, "name")).throwWhenInvalid();
        return snapshot(methodObserver).trail(name);
    }

    /**
     * The clade tree from its root. Our tree has one root, Eukaryota; more than one is our data's defect, counted at
     * WARN, and the tree is still answered from the first by display name, since the rest of the tree is sound. None
     * at all (no clade placed on EOL's tree: an empty database, a legal state, or a first build that failed, which the
     * build counted) is answered as the bare root of EOL's tree, {@link #LIFE}, with no children.
     */
    @Override
    public CladeTreeNode tree() {
        MethodObserver methodObserver = observer.forMethod("tree");
        CladeForest forest = snapshot(methodObserver);
        List<CladeInfo> roots = forest.roots();
        if (roots.isEmpty()) {
            return CladeTreeNode.of(LIFE, "Life", Optional.empty(), List.of());
        }
        methodObserver.state(i -> i.isTrue(roots.size() == 1, "singleRoot")).observe(Level.WARN);
        return treeNode(forest, roots.getFirst());
    }

    private static CladeTreeNode treeNode(CladeForest forest, CladeInfo clade) {
        List<CladeTreeNode> children = forest.children(clade.name()).stream()
                .map(child -> treeNode(forest, child))
                .toList();
        return CladeTreeNode.of(clade.name(), clade.displayName(), forest.stepOf(clade).rank(), children);
    }

    private static List<CladeStep> described(CladeForest forest, List<CladeInfo> clades,
                                             Map<CladeName, List<Citation>> references) {
        return clades.stream()
                .map(clade -> dressed(forest.stepOf(clade), clade.description(), references))
                .toList();
    }

    private static CladeStep dressed(CladeStep step, @Nullable Description description,
                                     Map<CladeName, List<Citation>> references) {
        List<Citation> cited = step.name() == null ? List.of() : references.getOrDefault(step.name(), List.of());
        return CladeForest.dressed(step, description, cited);
    }

    /**
     * The library citations each of {@code clades} rests on, sorted by title: its references in one read, and the
     * citations they name in one more, however many clades. A stored reference that fails its own invariants, a
     * citation that fails its own, and a reference naming a citation library does not hold (the save command refuses
     * one, so it is our data's defect) are each counted at WARN and left out.
     */
    private Map<CladeName, List<Citation>> references(MethodObserver methodObserver, Set<CladeName> clades) {
        List<CladeReference> references = cladeQuery.references().forCladeNames(clades).stream()
                .filter(methodObserver.<CladeReference>validState(Level.WARN,
                        (s, reference) -> s.namedEntity(reference, "reference")))
                .toList();
        if (references.isEmpty()) {
            return Map.of();
        }
        Set<CitationName> named = references.stream().map(CladeReference::citation).collect(Collectors.toSet());
        Map<CitationName, Citation> citations = citationQuery.findByNameSet(named).stream()
                .filter(methodObserver.<Citation>validState(Level.WARN, (s, citation) -> s.namedEntity(citation,
                        "citation")))
                .collect(Collectors.toMap(Citation::name, Function.identity(), (first, second) -> first));
        Predicate<CladeReference> known = methodObserver.validState(Level.WARN,
                (s, reference) -> s.isTrue(citations.containsKey(reference.citation()), "citationKnown"));
        return references.stream()
                .filter(known)
                .collect(Collectors.groupingBy(CladeReference::clade, Collectors.collectingAndThen(
                        Collectors.mapping(reference -> citations.get(reference.citation()),
                                Collectors.toCollection(ArrayList::new)),
                        cited -> {
                            cited.sort(Comparator.comparing(Citation::title));
                            return List.copyOf(cited);
                        })));
    }

    /**
     * The current snapshot, observed: it is read back from the cache, not built by the caller. One that breaks its
     * rules is counted at WARN in the caller's scope and still answered, since it is the only tree there is until the
     * next build; {@link CladeForest#of} refuses broken structure, so this is a guard.
     */
    private CladeForest snapshot(MethodObserver methodObserver) {
        CladeForest forest = tree.get();
        methodObserver.state(s -> s.readModel(forest, "forest")).observe(Level.WARN);
        return forest;
    }

    /** The snapshot cache's build: the forest, its WARN observations tagged with this method. */
    private CladeForest rebuild() {
        return build(observer.forMethod("rebuild"));
    }

    /** Every valid clade, and the lineages of their anchor nodes in one read. */
    private CladeForest build(MethodObserver methodObserver) {
        // a stored clade that fails its own invariants is counted and left out of the tree (J4)
        List<CladeInfo> clades = Pages.stream(PAGE_SIZE, cladeQuery.infos()::findPage)
                .filter(methodObserver.<CladeInfo>validState(Level.WARN, (s, info) -> s.namedEntity(info, "clade")))
                .toList();
        Set<EolPageId> anchors = clades.stream().map(CladeForest::anchorOf).collect(Collectors.toSet());
        Predicate<EolLineage> validLineage = methodObserver.validState(Level.WARN,
                (s, lineage) -> s.readModel(lineage, "lineage"));
        Map<EolPageId, EolLineage> lineages = eolHierarchyQuery.taxa().lineages(anchors).entrySet().stream()
                .filter(entry -> validLineage.test(entry.getValue()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        // a clade whose anchor node EOL lacks (or whose lineage is invalid) is counted, and stands off the tree
        Predicate<CladeInfo> onEol = methodObserver.validState(Level.WARN,
                (s, info) -> s.isTrue(lineages.containsKey(CladeForest.anchorOf(info)), "anchorOnEol"));
        clades.forEach(onEol::test);
        return CladeForest.of(clades, lineages);
    }
}
