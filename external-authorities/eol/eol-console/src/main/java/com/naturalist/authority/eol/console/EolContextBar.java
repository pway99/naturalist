package com.naturalist.authority.eol.console;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeView;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The two rows an EOL taxon page shares with the catalogue's clade pages, read off the tree of life's view of the
 * page's lineage ({@code TreeOfLifeQuery.outlineOf}): the tree-of-life row, the clades above the taxon and then the
 * taxon itself, and the rank row, every step above it that holds a Linnaean rank and then the taxon. A step that is
 * one of our clades links back to its clade page in the console its region routes it to (plant clades to
 * {@code /plants/clades/}, Arachnida and below to {@code /arachnids/clades/}, other animal clades and the shared root
 * to {@code /insects/clades/}); a plain EOL node links to its page here, or nowhere when EOL gives it no page id. The
 * routing rule is the consoles' own ({@code CladeNav}, {@code PlantCladeTree}, {@code ArachnidCladeTree}); the
 * consoles share no code, so it lives once in each.
 *
 * @param tree the taxon as the tree of life shows it, the taxon its subject
 */
public record EolContextBar(CladeView tree) implements ReadModel {

    private static final Observer observer = Observer.forClass(EolContextBar.class);

    public static EolContextBar of(CladeView tree) {
        return new EolContextBar(tree);
    }

    /** True when the tree-of-life row holds a clade: one above the taxon, or the taxon itself is one. */
    public boolean hasClades() {
        return !tree.cladeAncestry().isEmpty() || tree.subject().name() != null;
    }

    /** The tree-of-life row: the clades above the taxon, root first, then the taxon itself. */
    public List<CladeStep> cladeSteps() {
        List<CladeStep> steps = new ArrayList<>(tree.cladeAncestry());
        steps.add(tree.subject());
        return List.copyOf(steps);
    }

    /** The rank row above the taxon: every step of its trail that holds a Linnaean rank, root first. */
    public List<CladeStep> rankedAncestry() {
        return tree.ancestry().stream()
                .filter(step -> step.rank().isPresent())
                .toList();
    }

    /** True for the taxon's own step, which the rows show unlinked. */
    public boolean isSubject(CladeStep step) {
        return tree.subject().equals(step);
    }

    /** The narrower clades {@code step}'s hover menu offers; none for a step that names no clade. */
    public List<CladeStep> narrowerOf(CladeStep step) {
        // a malformed step offers no menu: counted, and the row renders on
        if (observer.arguments("narrowerOf", i -> i
                .valueObject(step, "step"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        return step.name() == null ? List.of() : tree.narrower().getOrDefault(step.name(), List.of());
    }

    /**
     * The step's page: its clade page for one of our clades, its EOL page here for a plain node, or null (shown as
     * plain text) for a node EOL gives no page id and, counted, for a malformed step.
     */
    public static @Nullable String pageUrl(CladeStep step) {
        // a malformed step has no page: counted, and it renders as plain text
        if (observer.arguments("pageUrl", i -> i
                .valueObject(step, "step"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        if (step.kind() == CladeStep.Kind.EOL_NODE) {
            return step.node() == null ? null : "/eol/pages/" + NamedValues.value(step.node());
        }
        // a checked kebab-case slug, which is why plain concatenation is safe
        String slug = NamedValues.value(step.name());
        return switch (step.region()) {
            case ARACHNID -> "/arachnids/clades/" + slug;
            case PLANT -> "/plants/clades/" + slug;
            case ANIMAL, ROOT -> "/insects/clades/" + slug;
        };
    }

    /** {@code KINGDOM} → {@code "Kingdom"}; null for a step that holds no Linnaean rank and, counted, a malformed one. */
    public static @Nullable String rankLabel(CladeStep step) {
        // a malformed step shows no rank label: counted, and the row renders on
        if (observer.arguments("rankLabel", i -> i
                .valueObject(step, "step"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return step.rank().map(EolContextBar::label).orElse(null);
    }

    private static String label(LinealRank rank) {
        String name = rank.name();
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .readModel(tree, "tree");
    }
}
