package com.naturalist.observability.constraints;

import com.naturalist.observability.Constraint;
import com.naturalist.observability.ConstraintCollection;
import com.naturalist.observability.Constraints;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        ConstraintCollection.walk(accumulator.collected(), "", constraint -> !constraint.isValid(), this::keep);
    }

    List<Constraint<?>> constraints() {
        return List.copyOf(found.values());
    }

    private void keep(Constraint<?> constraint) {
        found.putIfAbsent(constraint.name(), constraint);
    }
}
