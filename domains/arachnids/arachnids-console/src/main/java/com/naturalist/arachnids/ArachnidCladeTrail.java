package com.naturalist.arachnids;

import com.naturalist.clades.CladeName;
import com.naturalist.library.CladeStep;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The two tree rows for one arachnid page. {@code steps} are the field-guide clades (root → subject), with the narrower
 * clades each named step's hover menu offers (the clade view's {@code narrower}) and the clade whose own page this is,
 * if any, shown as the bold, unlinked node. {@code lineage} is the evolutionary lineage: EOL's tree from the first of
 * our clades down to the subject, ranked and unranked nodes alike, its middle folded when long.
 */
public record ArachnidCladeTrail(List<CladeStep> steps, List<CladeStep> lineage, Map<CladeName, List<CladeStep>> narrower,
                                 @Nullable CladeName current) {

    private static final Observer observer = Observer.forClass(ArachnidCladeTrail.class);

    private static final ArachnidCladeTrail NONE = new ArachnidCladeTrail(List.of(), List.of(), Map.of(), null);

    /** No trail: the page renders without its Tree of Life row. */
    public static ArachnidCladeTrail none() {
        return NONE;
    }

    public boolean isEmpty() {
        return steps == null || steps.isEmpty();
    }

    /** Whether {@code step} is the clade whose own page this is. */
    public boolean isCurrent(CladeStep step) {
        // a malformed step is no clade's own page: counted, and the trail renders on
        if (observer.arguments("isCurrent", i -> i
                .valueObject(step, "step"))
                .observe(Level.WARN)
                .isNotValid()) {
            return false;
        }
        return current != null && current.equals(step.name());
    }

    /** The narrower (child) clades of {@code step}; none for a step that names no clade. */
    public List<CladeStep> narrowerOf(CladeStep step) {
        // a malformed step offers no menu: counted, and the trail renders on
        if (observer.arguments("narrowerOf", i -> i
                .valueObject(step, "step"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        if (step.name() == null || narrower == null) {
            return List.of();
        }
        return narrower.getOrDefault(step.name(), List.of());
    }

    private static final int LINEAGE_HEAD = 2;
    private static final int LINEAGE_TAIL = 3;

    /**
     * The eyebrow above {@code step} in the lineage row: the Linnaean rank it holds ({@code PHYLUM} → {@code "Phylum"}),
     * or null for an unranked clade, which the row marks as a plain clade, and, counted, for a malformed step.
     */
    public @Nullable String rankOf(CladeStep step) {
        // a malformed step shows no rank: counted, and the row renders on
        if (observer.arguments("rankOf", i -> i
                .valueObject(step, "step"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return step.rank()
                .map(rank -> rank.name().charAt(0) + rank.name().substring(1).toLowerCase(Locale.ROOT))
                .orElse(null);
    }

    /**
     * How many lineage steps the row folds away until the reader opens it: those between the first {@value #LINEAGE_HEAD}
     * and the last {@value #LINEAGE_TAIL}, once at least two would fold (one is shown rather than folded), else none.
     */
    public int foldedCount() {
        if (lineage == null) {
            return 0;
        }
        return lineage.size() - LINEAGE_HEAD - LINEAGE_TAIL >= 2 ? lineage.size() - LINEAGE_HEAD - LINEAGE_TAIL : 0;
    }

    /**
     * True when the lineage step at {@code index} is one the row folds away until the reader opens it.
     */
    public boolean folded(int index) {
        int folded = foldedCount();
        return folded > 0 && index >= LINEAGE_HEAD && index < LINEAGE_HEAD + folded;
    }
}
