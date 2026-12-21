package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeView;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Builds the three tree rows of an insect page ({@link InsectTrees}) for the naturalist app, by the rules the insects
 * console's context bar follows: the trail is anchored on the deepest clade placement across the page's lineage, the
 * page's own entity first, else on Class Insecta; the evolutionary lineage and the field-guide clades are read off that
 * clade's {@link CladeView}; the Linnaean ranks are the ranked steps of the trail to Insecta, each with a menu across
 * to the other catalogues at its rank, then the page's own ranks.
 * <p>
 * The console keeps its own copy of these rules ({@code InsectsController}, {@code InsectCladeAnchors}) with its URLs;
 * this one answers words and slugs, and links nothing. It reads only the tree of life's snapshot, which costs no read.
 */
final class InsectTreeBuilder {

    /** Every catalogued insect sits at least within Class Insecta: the floor of every trail. */
    static final CladeName INSECTA = CladeName.of("insecta");

    /** The clades each organism catalogue covers, which a rank step's menu crosses to. */
    private static final Set<CladeName> CATALOGUES = Set.of(INSECTA, CladeName.of("arachnida"), CladeName.of("plantae"));

    private static final Observer observer = Observer.forClass(InsectTreeBuilder.class);

    private final TreeOfLifeQuery treeOfLifeQuery;

    InsectTreeBuilder(TreeOfLifeQuery treeOfLifeQuery) {
        this.treeOfLifeQuery = Objects.requireNonNull(treeOfLifeQuery, "treeOfLifeQuery");
    }

    /** The rows of a page of no one entity, such as the orders list: down to Class Insecta, with no gap. */
    InsectTrees forCatalogue() {
        return trees(List.of(), List.of());
    }

    /** The rows of {@code insect}'s species page: its trail, then its order, family, genus and species as ranks. */
    InsectTrees forSpecies(Insect insect) {
        MethodObserver methodObserver = observer.forMethod("forSpecies");
        methodObserver.arguments(i -> i
                .notNull(insect, "insect")
                .whenNotNull(insect, c -> c.notNull(insect.species(), "species")))
                .throwWhenInvalid();
        InsectSpeciesInfo species = insect.species().info();
        String binomial = insect.binomial();
        List<LineageEntry> lineage = new ArrayList<>();
        List<InsectRankStep> ranks = new ArrayList<>();
        lineage.add(new LineageEntry(species.placedIn(), binomial));
        if (insect.genus() != null) {
            InsectGenusInfo genus = insect.genus().info();
            lineage.add(new LineageEntry(genus.placedIn(), NamedValues.value(genus.genus())));
        }
        if (insect.family() != null) {
            InsectFamilyInfo family = insect.family().info();
            lineage.add(new LineageEntry(family.placedIn(), NamedValues.value(family.family())));
        }
        if (insect.order() != null) {
            InsectOrderInfo order = insect.order().info();
            lineage.add(new LineageEntry(order.placedIn(), NamedValues.value(order.order())));
            ranks.add(own("Order", NamedValues.value(order.order()), NamedValues.value(order.name())));
        }
        if (insect.family() != null) {
            InsectFamilyInfo family = insect.family().info();
            ranks.add(own("Family", NamedValues.value(family.family()), NamedValues.value(family.name())));
        }
        if (insect.genus() != null) {
            InsectGenusInfo genus = insect.genus().info();
            ranks.add(own("Genus", NamedValues.value(genus.genus()), NamedValues.value(genus.name())));
        }
        ranks.add(own("Species", binomial, NamedValues.value(species.name())));
        return trees(lineage, ranks);
    }

    private static InsectRankStep own(String rank, String label, String slug) {
        return new InsectRankStep(rank, label, null, slug, List.of());
    }

    /**
     * The rows for a page whose {@code lineage} runs from its own entity up (empty for a page of no one entity), with
     * {@code ownRanks} after the ranked clades.
     */
    private InsectTrees trees(List<LineageEntry> lineage, List<InsectRankStep> ownRanks) {
        MethodObserver methodObserver = observer.forMethod("trees");
        Anchor anchor = anchor(lineage);
        Optional<CladeView> found = treeOfLifeQuery.outline(anchor.clade());
        List<InsectRankStep> ranks = new ArrayList<>(rankedClades());
        ranks.addAll(ownRanks);
        // an anchor the tree does not know, or a malformed view of it, leaves the page without its two tree rows:
        // counted, our catalog or tree to fix; the ranks row renders on
        if (methodObserver.state(s -> s
                .readModel(found.orElse(null), "anchorClade"))
                .observe(Level.WARN)
                .isNotValid()) {
            return new InsectTrees(List.of(), List.of(), List.copyOf(ranks), null);
        }
        CladeView view = found.get();
        List<CladeStep> clades = new ArrayList<>(view.cladeAncestry());
        clades.add(view.subject());
        return new InsectTrees(
                view.lineage().stream().map(InsectTreeBuilder::step).toList(),
                clades.stream()
                        .filter(step -> step.name() != null)
                        .map(step -> new InsectCladeStep(step.displayName(), NamedValues.value(step.name()),
                                step.kind() == CladeStep.Kind.BETWEEN_RUNGS,
                                view.narrower().getOrDefault(step.name(), List.of()).stream()
                                        .map(InsectTreeBuilder::step)
                                        .toList()))
                        .toList(),
                List.copyOf(ranks),
                anchor.gapLabel());
    }

    /**
     * The steps of the trail to Insecta that hold a Linnaean rank (Kingdom Animalia, Phylum Arthropoda, Class Insecta),
     * each with the other catalogues at its rank. The unranked clades between them are the lineage row's alone.
     */
    private List<InsectRankStep> rankedClades() {
        MethodObserver methodObserver = observer.forMethod("rankedClades");
        List<CladeStep> ancestry = treeOfLifeQuery.ancestry(INSECTA);
        // a tree that does not know Insecta leaves the ranks row without its clades: counted, our tree to fix
        methodObserver.state(s -> s
                .notEmpty(ancestry, "insectaKnown"))
                .observe(Level.WARN);
        TreeOfLifeQuery.CladeTreeNode tree = treeOfLifeQuery.tree();
        // a malformed tree offers no way across to the other catalogues: counted, our tree to fix; the row renders on
        boolean treeRefused = methodObserver.state(s -> s
                .readModel(tree, "tree"))
                .observe(Level.WARN)
                .isNotValid();
        return ancestry.stream()
                // a malformed step is left out of the row: counted, our tree to fix
                .filter(methodObserver.validState(Level.WARN, (s, step) -> s
                        .valueObject(step, "step")))
                .filter(step -> step.rank().isPresent())
                .map(step -> new InsectRankStep(words(step.rank().get()), step.displayName(),
                        step.name() == null ? null : NamedValues.value(step.name()), null,
                        treeRefused || step.name() == null ? List.of() : peersOf(tree, step.name())))
                .toList();
    }

    /** One entry per catalogue in a group of {@code name}'s rank: "Arachnida", or "Plantae › …" when it lies below. */
    private static List<InsectRankPeer> peersOf(TreeOfLifeQuery.CladeTreeNode tree, CladeName name) {
        return tree.peerRoutes(name, CATALOGUES).stream()
                .map(route -> new InsectRankPeer(route.size() == 1
                                ? route.getFirst().displayName()
                                : route.getFirst().displayName() + " › " + route.getLast().displayName(),
                        NamedValues.value(route.getLast().name())))
                .toList();
    }

    private static InsectTreeStep step(CladeStep step) {
        return new InsectTreeStep(step.displayName(), step.rank().map(InsectTreeBuilder::words).orElse(null),
                step.name() == null ? null : NamedValues.value(step.name()),
                step.node() == null ? null : NamedValues.value(step.node()));
    }

    /** {@code PHYLUM} → {@code "Phylum"}. */
    private static String words(LinealRank rank) {
        String name = rank.name();
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }

    /**
     * The clade the trail anchors on: the deepest placement across {@code lineage} (the page's own entity first), else
     * the Insecta floor; with the page's entity as the gap label when the anchor is not its own placement.
     */
    private static Anchor anchor(List<LineageEntry> lineage) {
        MethodObserver methodObserver = observer.forMethod("anchor");
        String currentLabel = null;
        for (int index = 0; index < lineage.size(); index++) {
            LineageEntry entry = lineage.get(index);
            // an entry placed by no clade name is left out of the walk: counted, our lineage to fix
            if (methodObserver.state(s -> s
                    .entityNameOrNull(entry.placedIn(), "placedIn"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            if (index == 0) {
                currentLabel = entry.displayName();
            }
            if (entry.placedIn() != null) {
                return new Anchor(entry.placedIn(), index == 0 ? null : currentLabel);
            }
        }
        return new Anchor(INSECTA, currentLabel);
    }

    /** One rank of a page's lineage: its clade placement, if it has one, and how the page names it. */
    private record LineageEntry(@Nullable CladeName placedIn, String displayName) {
    }

    private record Anchor(CladeName clade, @Nullable String gapLabel) {
    }
}
