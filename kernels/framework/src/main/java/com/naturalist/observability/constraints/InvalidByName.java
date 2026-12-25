package com.naturalist.observability.constraints;

import com.naturalist.observability.Constraint;
import com.naturalist.observability.ConstraintCollection;
import com.naturalist.observability.Constraints;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The invalid constraints found among many elements, one for each name: a field that many elements fail is one
 * violation, and no element's position enters the name.
 */
final class InvalidByName {

    private final Map<String, Constraint<?>> found = new LinkedHashMap<>();

    /** Runs the checks of one element and keeps those that fail, everything nested below them included. */
    void check(Consumer<Constraints> checks) {
        Constraints accumulator = new Constraints();
        checks.accept(accumulator);
        for (Constraint<?> child : accumulator.collected()) {
            keep(child);
            if (child instanceof ConstraintCollection nested) {
                nested.collectConstraints().forEach(this::keep);
            }
        }
    }

    Set<Constraint<?>> constraints() {
        return new LinkedHashSet<>(found.values());
    }

    private void keep(Constraint<?> constraint) {
        if (!constraint.isValid()) {
            found.putIfAbsent(constraint.name(), constraint);
        }
    }
}
