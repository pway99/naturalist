package com.naturalist.library;

import com.naturalist.authority.CitationName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.clades.CladeInfo;
import com.naturalist.clades.CladeName;
import com.naturalist.clades.CladeQuery;
import com.naturalist.clades.CladeReference;
import com.naturalist.data.Pages;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Library's tree-of-life port, implemented here in clades-core: the clades domain's bookmarks and between-rungs clades
 * overlaid on EOL's lineages. It sits in library's package, in this module, because clades-core already reads
 * library's {@code CitationQuery}, so library-core cannot read clades (Pat's ruling, 2026-12-08), and because the test
 * graph finds a port's implementation in the port's own package.
 * <p>
 * The forest is read whole, three reads however many clades: every clade, the lineages of their anchor nodes, and
 * every clade's references. One page asks the tree several times (its trail, the class intros, the life stages of each
 * taxon it builds), so the forest is kept for {@link #FRESH_FOR} and read again after that: the clades change by a
 * seed or a migration and EOL's tree by an import, never within a page. The clades and lineages it reads are its own
 * to judge (J4): an invalid one is counted at WARN and left out, and so is a clade whose anchor node EOL lacks, which
 * then stands alone.
 */
@DomainService
class TreeOfLifeQueryImpl implements TreeOfLifeQuery {

    private static final Observer observer = Observer.forClass(TreeOfLifeQueryImpl.class);

    /** One page holds the whole curated set (32 clades today). */
    private static final Integer PAGE_SIZE = 1000;

    /** How long a read forest answers before it is read again. */
    static final Duration FRESH_FOR = Duration.ofMinutes(5);

    private final CladeQuery cladeQuery;
    private final EolHierarchyQuery eolHierarchyQuery;

    private volatile @Nullable CladeForest forest;
    private volatile long forestReadAt;

    TreeOfLifeQueryImpl(CladeQuery cladeQuery, EolHierarchyQuery eolHierarchyQuery) {
        this.cladeQuery = Objects.requireNonNull(cladeQuery, "cladeQuery");
        this.eolHierarchyQuery = Objects.requireNonNull(eolHierarchyQuery, "eolHierarchyQuery");
    }

    @Override
    public Optional<CladeView> getByName(CladeName name) {
        MethodObserver methodObserver = observer.forMethod("getByName");
        methodObserver.arguments(i -> i.entityName(name, "name")).throwWhenInvalid();
        CladeForest forest = forest(methodObserver);
        Optional<CladeInfo> found = forest.clade(name);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        List<CladeStep> trail = forest.trail(name);
        List<CladeStep> children = described(forest, forest.children(name));
        Map<CladeName, List<CladeStep>> narrower = new LinkedHashMap<>();
        trail.stream()
                .map(CladeStep::name)
                .filter(Objects::nonNull)
                .forEach(stepName -> narrower.put(stepName,
                        stepName.equals(name) ? children : described(forest, forest.children(stepName))));
        return Optional.of(new CladeView(
                forest.dressed(trail.getLast(), found.get().description()),
                trail.subList(0, trail.size() - 1).stream().map(step -> forest.dressed(step, null)).toList(),
                children,
                Collections.unmodifiableMap(narrower)));
    }

    @Override
    public List<CladeStep> ancestry(CladeName name) {
        MethodObserver methodObserver = observer.forMethod("ancestry");
        methodObserver.arguments(i -> i.entityName(name, "name")).throwWhenInvalid();
        CladeForest forest = forest(methodObserver);
        return forest.trail(name).stream().map(step -> forest.dressed(step, null)).toList();
    }

    /**
     * The clade tree from its root. Our tree has one root, Eukaryota; more than one is our data's defect, counted at
     * WARN, and the tree is still answered from the first by display name, since the rest of the tree is sound. None
     * at all (no clade placed on EOL's tree) leaves no tree to answer, so it is refused.
     */
    @Override
    public CladeTreeNode tree() {
        MethodObserver methodObserver = observer.forMethod("tree");
        CladeForest forest = forest(methodObserver);
        List<CladeInfo> roots = forest.roots();
        methodObserver.state(i -> i.notEmpty(roots, "roots")).throwWhenInvalid();
        methodObserver.state(i -> i.isTrue(roots.size() == 1, "singleRoot")).observe(Level.WARN);
        return treeNode(forest, roots.getFirst());
    }

    private static CladeTreeNode treeNode(CladeForest forest, CladeInfo clade) {
        List<CladeTreeNode> children = forest.children(clade.name()).stream()
                .map(child -> treeNode(forest, child))
                .toList();
        return CladeTreeNode.of(clade.name(), clade.displayName(), forest.stepOf(clade).rank(), children);
    }

    private static List<CladeStep> described(CladeForest forest, List<CladeInfo> clades) {
        return clades.stream()
                .map(clade -> forest.dressed(forest.stepOf(clade), clade.description()))
                .toList();
    }

    /** The forest read last, or a fresh one when it is older than {@link #FRESH_FOR} or none was read yet. */
    private CladeForest forest(MethodObserver methodObserver) {
        CladeForest kept = forest;
        if (kept != null && System.nanoTime() - forestReadAt < FRESH_FOR.toNanos()) {
            return kept;
        }
        CladeForest read = read(methodObserver);
        forestReadAt = System.nanoTime();
        forest = read;
        return read;
    }

    /** Every valid clade, the lineages of their anchor nodes in one read, and every clade's references. */
    private CladeForest read(MethodObserver methodObserver) {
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
        // a stored reference that fails its own invariants is counted and left out
        Map<CladeName, List<CitationName>> references = Pages.stream(PAGE_SIZE, cladeQuery.references()::findPage)
                .filter(methodObserver.<CladeReference>validState(Level.WARN,
                        (s, reference) -> s.namedEntity(reference, "reference")))
                .collect(Collectors.groupingBy(CladeReference::clade, Collectors.collectingAndThen(
                        Collectors.mapping(CladeReference::citation, Collectors.toCollection(ArrayList::new)),
                        citations -> {
                            citations.sort(Comparator.comparing(NamedValues::value));
                            return List.copyOf(citations);
                        })));
        return CladeForest.of(clades, lineages, references);
    }
}
