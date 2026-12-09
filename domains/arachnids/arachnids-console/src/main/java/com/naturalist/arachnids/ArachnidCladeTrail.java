package com.naturalist.arachnids;

import com.naturalist.clades.CladeName;
import com.naturalist.library.CladeStep;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * The phylogenetic breadcrumb row for one arachnid page: the clade steps (root → subject), the narrower clades each
 * named step's hover menu offers (the clade view's {@code narrower}), and the clade whose own page this is, if any,
 * shown as the bold, unlinked node.
 */
public record ArachnidCladeTrail(List<CladeStep> steps, Map<CladeName, List<CladeStep>> narrower,
                                 @Nullable CladeName current) {

    private static final Observer observer = Observer.forClass(ArachnidCladeTrail.class);

    private static final ArachnidCladeTrail NONE = new ArachnidCladeTrail(List.of(), Map.of(), null);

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
}
