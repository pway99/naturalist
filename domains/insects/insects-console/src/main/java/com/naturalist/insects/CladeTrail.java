package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.library.CladeStep;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * The two tree rows for one insect page. {@code steps} are the field-guide clades (root → subject), with the narrower
 * clades each named node's hover menu offers (the clade view's {@code narrower}), plus an optional gap label naming the
 * current catalog entity when it has no clade of its own. {@code lineage} is the evolutionary lineage: EOL's tree from
 * the first of our clades down to the subject, ranked and unranked nodes alike, its middle folded when long.
 */
public record CladeTrail(List<CladeStep> steps, List<CladeStep> lineage, Map<CladeName, List<CladeStep>> narrower, String gapLabel) {

    private static final Observer observer = Observer.forClass(CladeTrail.class);

    public boolean hasGap() {
        return StringUtils.isNotBlank(gapLabel);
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

    /**
     * The eyebrow above {@code step}: the Linnaean rank it holds ({@code PHYLUM} → {@code "Phylum"}), or null for an
     * unranked clade, which the row marks as a plain clade, and, counted, for a malformed step.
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
                .map(rank -> StringUtils.capitalize(rank.name().toLowerCase(Locale.ROOT)))
                .orElse(null);
    }

    private static final int LINEAGE_HEAD = 2;
    private static final int LINEAGE_TAIL = 3;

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
