package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.library.CladeStep;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;

/**
 * The phylogenetic breadcrumb row for one insect page: the real clade nodes
 * (root → subject), the narrower clades each named node's hover menu offers (the clade view's
 * {@code narrower}), plus an optional gap label naming the current catalog entity when it has no
 * clade of its own.
 */
public record CladeTrail(List<CladeStep> steps, Map<CladeName, List<CladeStep>> narrower, String gapLabel) {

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
}
