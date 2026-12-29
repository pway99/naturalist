package com.naturalist.library;

import com.naturalist.authority.Citation;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolRank;
import com.naturalist.clades.CladeInfo;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.naturalist.observability.Rules.only;

/**
 * The clades laid over EOL's tree: every clade's trail, parent and child clades, built from the clades and the lineages
 * of their anchor nodes, each read once by {@link TreeOfLifeQueryImpl}. Structure only: a view reads its references
 * itself and {@link #dressed dresses} its steps with them. Every trail is built in {@link #of}, so nothing in a forest
 * changes after it is built, and one forest is shared by any number of readers.
 * <p>
 * A clade's anchor is its bookmarked node, or a between-rungs clade's {@code upper}. The trail of a lineage walks it
 * root first: a node a clade bookmarks is that clade's step, any other node a plain EOL step, and after each node come
 * the between-rungs clades under it that gather a later node of the lineage, the larger lower set first (so a clade
 * gathering all of another's comes before it). A between-rungs clade's own trail is its upper node's, then the
 * between-rungs clades under the same node that gather all of its lower set, then itself. A clade's parent is the last
 * clade before it on its trail. A clade whose anchor EOL lacks ({@code lineages} has none) is in no trail and no tree:
 * it stands alone, in the root region.
 */
record CladeForest(List<CladeInfo> clades, Map<EolPageId, EolLineage> lineages, Layout layout)
        implements ReadModel {

    private static final Observer observer = Observer.forClass(CladeForest.class);

    private static final EolPageId METAZOA = EolPageId.of("1");
    private static final EolPageId ARCHAEPLASTIDA = EolPageId.of("42430800");
    private static final EolPageId ARACHNIDA = EolPageId.of("165");
    private static final EolPageId VERTEBRATA = EolPageId.of("2774383");

    /** EOL's rank terms that name a Linnaean rung; every other term (subphylum, superfamily, tribe) has none. */
    private static final Map<String, LinealRank> LINEAL_RANKS = Map.of(
            "kingdom", LinealRank.KINGDOM,
            "phylum", LinealRank.PHYLUM,
            "class", LinealRank.CLASS,
            "order", LinealRank.ORDER,
            "family", LinealRank.FAMILY,
            "genus", LinealRank.GENUS,
            "species", LinealRank.SPECIES);

    /** Between-rungs clades under one node: the larger lower set first, then by name. */
    private static final Comparator<CladeInfo> LARGER_FIRST = Comparator
            .comparingInt((CladeInfo info) -> -betweenRungs(info).lower().size())
            .thenComparing(info -> NamedValues.value(info.name()));

    private static final Comparator<CladeInfo> BY_DISPLAY_NAME = Comparator
            .comparing(CladeInfo::displayName)
            .thenComparing(info -> NamedValues.value(info.name()));

    /**
     * The forest over {@code clades} and the lineages of their anchor nodes; a clade whose anchor has no lineage there
     * stands alone. The caller hands on only valid clades and lineages (the query
     * counts and leaves out the rest), so the element checks here are guards. Two clades of one name, or two bookmarks
     * on one EOL node, are structure the writer guarantees and no trail can answer around: refused (J4).
     */
    static CladeForest of(List<CladeInfo> clades, Map<EolPageId, EolLineage> lineages) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .observableCollection(clades, "clades")
                .entries(lineages, "lineages",
                        (c, node) -> c.namedValue(node, "node"),
                        (c, lineage) -> c.readModel(lineage, "lineage")))
                .throwWhenInvalid();
        methodObserver.state(i -> i
                .isTrue(clades.stream().map(CladeInfo::name).distinct().count() == clades.size(), "uniqueName")
                .isTrue(bookmarkNodes(clades).distinct().count() == bookmarkNodes(clades).count(), "uniqueBookmark"))
                .throwWhenInvalid();
        return new CladeForest(List.copyOf(clades), Map.copyOf(lineages), new Layout(clades, lineages));
    }

    /** The forest of no clades: what the tree answers before its first build succeeds. */
    static CladeForest empty() {
        return new CladeForest(List.of(), Map.of(), new Layout(List.of(), Map.of()));
    }

    private static Stream<EolPageId> bookmarkNodes(List<CladeInfo> clades) {
        return clades.stream()
                .map(CladeInfo::placement)
                .filter(CladeInfo.OnEol.class::isInstance)
                .map(placement -> ((CladeInfo.OnEol) placement).node());
    }

    /** The EOL node a clade hangs from: its bookmarked node, or a between-rungs clade's upper node. */
    static EolPageId anchorOf(CladeInfo info) {
        observer.arguments("anchorOf", i -> i
                .namedEntity(info, "info", only(CladeInfo::placement)))
                .throwWhenInvalid();
        return switch (info.placement()) {
            case CladeInfo.OnEol onEol -> onEol.node();
            case CladeInfo.BetweenRungs between -> between.upper();
        };
    }

    /** How many clades the forest holds. */
    int size() {
        return layout.size();
    }

    Optional<CladeInfo> clade(CladeName name) {
        observer.arguments("clade", i -> i
                .entityName(name, "name"))
                .throwWhenInvalid();
        return layout.clade(name);
    }

    /**
     * The clade's trail, root first and the clade itself last, with no descriptions and no references; the clade's one
     * step for a clade off the tree, none for an unknown name.
     */
    List<CladeStep> trail(CladeName name) {
        observer.arguments("trail", i -> i
                .entityName(name, "name"))
                .throwWhenInvalid();
        return layout.trail(name);
    }

    /** The trail of {@code lineage}, laid out as a placed clade's own. */
    List<CladeStep> trailThrough(EolLineage lineage) {
        observer.arguments("trailThrough", i -> i
                .readModel(lineage, "lineage"))
                .throwWhenInvalid();
        return layout.trailThrough(lineage);
    }

    /** The clade's child clades, by display name; none for a clade off the tree. */
    List<CladeInfo> children(CladeName name) {
        observer.arguments("children", i -> i
                .entityName(name, "name"))
                .throwWhenInvalid();
        return layout.children(name);
    }

    /** The clades with no clade above them; one (Eukaryota) in a whole tree. */
    List<CladeInfo> roots() {
        return layout.roots();
    }

    /** The step a clade shows as its own: the last step of its trail. */
    CladeStep stepOf(CladeInfo info) {
        MethodObserver methodObserver = observer.forMethod("stepOf");
        methodObserver.arguments(i -> i
                .namedEntity(info, "info", only(CladeInfo::name)))
                .throwWhenInvalid();
        List<CladeStep> trail = layout.trail(info.name());
        methodObserver.state(s -> s
                .notEmpty(trail, "knownClade"))
                .throwWhenInvalid();
        return trail.getLast();
    }

    /**
     * Every clade and lineage is valid, no two clades share a name, and no two bookmark one EOL node: the rules
     * {@link #of} refuses a forest for breaking. The snapshot cache checks them at every build and refuses a forest
     * that breaks them, so a reader of the cached forest does not observe them again.
     */
    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .observableCollection(clades, "clades")
                .entries(lineages, "lineages",
                        (c, node) -> c.namedValue(node, "node"),
                        (c, lineage) -> c.readModel(lineage, "lineage"))
                .isTrue(clades == null || clades.stream().map(CladeInfo::name).distinct().count() == clades.size(),
                        "uniqueName")
                .isTrue(clades == null || bookmarkNodes(clades).distinct().count() == bookmarkNodes(clades).count(),
                        "uniqueBookmark")
                .notNull(layout, "layout");
    }

    /** {@code step} as shown: with {@code description} and the citations its clade rests on. */
    static CladeStep dressed(CladeStep step, @Nullable Description description, List<Citation> cited) {
        observer.arguments("dressed", i -> i
                .valueObject(step, "step")
                .valueObjectOrNull(description, "description")
                .observableCollection(cited, "cited"))
                .throwWhenInvalid();
        return CladeStep.of(step.kind(), step.name(), step.displayName(), step.node(), step.eolName(), step.rank(),
                step.region(), description, cited);
    }

    /** The one step of a clade whose anchor EOL lacks. */
    private static CladeStep standalone(CladeInfo info) {
        return switch (info.placement()) {
            case CladeInfo.OnEol onEol -> CladeStep.of(CladeStep.Kind.BOOKMARK, info.name(), info.displayName(),
                    onEol.node(), null, Optional.empty(), CladeRegion.ROOT, null, List.of());
            case CladeInfo.BetweenRungs ignored -> betweenRungsStep(info, CladeRegion.ROOT);
        };
    }

    private static CladeStep betweenRungsStep(CladeInfo info, CladeRegion region) {
        return CladeStep.of(CladeStep.Kind.BETWEEN_RUNGS, info.name(), info.displayName(), null, null,
                Optional.empty(), region, null, List.of());
    }

    private static CladeInfo.BetweenRungs betweenRungs(CladeInfo info) {
        return (CladeInfo.BetweenRungs) info.placement();
    }

    private static Optional<LinealRank> linealRank(@Nullable EolRank rank) {
        return rank == null ? Optional.empty() : Optional.ofNullable(LINEAL_RANKS.get(NamedValues.value(rank)));
    }

    /**
     * The forest's indexes, computed once from its clades and lineages when it is built: every clade's trail, its
     * children and the roots. Not a domain type of its own; the forest's reads check their arguments and delegate to it.
     */
    private static final class Layout {

        private final Map<CladeName, CladeInfo> clades;
        private final Map<EolPageId, EolLineage> lineages;
        private final Map<EolPageId, CladeInfo> bookmarks;
        private final Map<EolPageId, List<CladeInfo>> betweenRungsByUpper;
        private final Map<CladeName, List<CladeStep>> trails;
        private final Map<CladeName, List<CladeInfo>> children;
        private final List<CladeInfo> roots;

        private Layout(List<CladeInfo> clades, Map<EolPageId, EolLineage> lineages) {
            this.clades = clades.stream()
                    .collect(Collectors.toMap(CladeInfo::name, Function.identity(), (first, second) -> first, LinkedHashMap::new));
            this.lineages = Map.copyOf(lineages);
            this.bookmarks = clades.stream()
                    .filter(info -> info.placement() instanceof CladeInfo.OnEol)
                    .collect(Collectors.toMap(info -> ((CladeInfo.OnEol) info.placement()).node(), Function.identity(),
                            (first, second) -> first));
            this.betweenRungsByUpper = clades.stream()
                    .filter(CladeInfo::isBetweenRungs)
                    .collect(Collectors.groupingBy(info -> betweenRungs(info).upper()));
            Map<CladeName, List<CladeStep>> trailsBuilt = new HashMap<>();
            for (CladeInfo info : this.clades.values()) {
                trailsBuilt.put(info.name(), isPlaced(info) ? trailOf(info) : List.of(standalone(info)));
            }
            this.trails = Map.copyOf(trailsBuilt);
            Map<CladeName, List<CladeInfo>> childrenBuilt = new HashMap<>();
            List<CladeInfo> rootsBuilt = new ArrayList<>();
            for (CladeInfo info : this.clades.values()) {
                if (isPlaced(info)) {
                    Optional<CladeName> parent = parentOf(info.name());
                    if (parent.isPresent()) {
                        childrenBuilt.computeIfAbsent(parent.get(), k -> new ArrayList<>()).add(info);
                    } else {
                        rootsBuilt.add(info);
                    }
                }
            }
            childrenBuilt.values().forEach(list -> list.sort(BY_DISPLAY_NAME));
            rootsBuilt.sort(BY_DISPLAY_NAME);
            this.children = childrenBuilt.entrySet().stream()
                    .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> List.copyOf(entry.getValue())));
            this.roots = List.copyOf(rootsBuilt);
        }

        /** How many clades the forest holds. */
        int size() {
            return clades.size();
        }

        private Optional<CladeInfo> clade(CladeName name) {
            return Optional.ofNullable(clades.get(name));
        }

        /** True when EOL has the clade's anchor, so the clade has a trail through EOL's tree and a place in the tree. */
        private boolean isPlaced(CladeInfo info) {
            return lineages.containsKey(anchorOf(info));
        }

        /**
         * The clade's trail, root first and the clade itself last, with no descriptions and no references; the clade's one
         * step for a clade off the tree, none for an unknown name.
         */
        private List<CladeStep> trail(CladeName name) {
            return trails.getOrDefault(name, List.of());
        }

        /**
         * The trail of {@code lineage}, laid out as a placed clade's own: its nodes root first, each a clade's step where
         * a clade bookmarks it, the between-rungs clades where they gather, and its last node last (no between-rungs clade
         * follows it, since none gathers a node below the lineage).
         */
        private List<CladeStep> trailThrough(EolLineage lineage) {
            return List.copyOf(lineageTrail(lineage));
        }

        /** The clade's child clades, by display name; none for a clade off the tree. */
        private List<CladeInfo> children(CladeName name) {
            return children.getOrDefault(name, List.of());
        }

        /** The clades with no clade above them; one (Eukaryota) in a whole tree. */
        List<CladeInfo> roots() {
            return roots;
        }

        /** The last clade before {@code name} on its trail; called only for a placed clade, whose trail is built. */
        private Optional<CladeName> parentOf(CladeName name) {
            List<CladeStep> trail = trails.get(name);
            for (int i = trail.size() - 2; i >= 0; i--) {
                CladeName stepName = trail.get(i).name();
                if (stepName != null) {
                    return Optional.of(stepName);
                }
            }
            return Optional.empty();
        }

        private List<CladeStep> trailOf(CladeInfo info) {
            List<CladeStep> trail = lineageTrail(lineages.get(anchorOf(info)));
            if (info.placement() instanceof CladeInfo.BetweenRungs between) {
                CladeRegion region = trail.getLast().region();
                betweenRungsByUpper.getOrDefault(between.upper(), List.of()).stream()
                        .filter(other -> !other.equals(info))
                        .filter(other -> betweenRungs(other).lower().containsAll(between.lower()))
                        .sorted(LARGER_FIRST)
                        .forEach(other -> trail.add(betweenRungsStep(other, region)));
                trail.add(betweenRungsStep(info, region));
            }
            return List.copyOf(trail);
        }

        private List<CladeStep> lineageTrail(EolLineage lineage) {
            List<EolLineage.Step> nodes = lineage.steps();
            List<CladeStep> trail = new ArrayList<>();
            boolean animal = false;
            boolean plant = false;
            boolean arachnid = false;
            boolean vertebrate = false;
            for (int i = 0; i < nodes.size(); i++) {
                EolLineage.Step node = nodes.get(i);
                EolPageId pageId = node.pageId();
                animal = animal || METAZOA.equals(pageId);
                plant = plant || ARCHAEPLASTIDA.equals(pageId);
                arachnid = arachnid || ARACHNIDA.equals(pageId);
                vertebrate = vertebrate || VERTEBRATA.equals(pageId);
                CladeRegion region = arachnid ? CladeRegion.ARACHNID
                        : vertebrate ? CladeRegion.VERTEBRATE
                        : plant ? CladeRegion.PLANT
                        : animal ? CladeRegion.ANIMAL
                        : CladeRegion.ROOT;
                Optional<LinealRank> rank = linealRank(node.rank());
                CladeInfo bookmark = pageId == null ? null : bookmarks.get(pageId);
                trail.add(bookmark == null
                        ? CladeStep.of(CladeStep.Kind.EOL_NODE, null, node.canonicalName(), pageId, node.canonicalName(),
                        rank, region, null, List.of())
                        : CladeStep.of(CladeStep.Kind.BOOKMARK, bookmark.name(), bookmark.displayName(), pageId,
                        node.canonicalName(), rank, region, null, List.of()));
                if (pageId != null) {
                    Set<EolPageId> later = nodes.subList(i + 1, nodes.size()).stream()
                            .map(EolLineage.Step::pageId)
                            .filter(Objects::nonNull)
                            .collect(Collectors.toSet());
                    betweenRungsByUpper.getOrDefault(pageId, List.of()).stream()
                            .filter(between -> !Collections.disjoint(betweenRungs(between).lower(), later))
                            .sorted(LARGER_FIRST)
                            .forEach(between -> trail.add(betweenRungsStep(between, region)));
                }
            }
            return trail;
        }
    }
}
