package com.naturalist.observability;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Composite node in the constraint graph.
 * <p>
 * A {@code ConstraintCollection} exposes child constraints that {@link #walk} descends into, naming each by its path
 * through the graph in dotted notation (e.g. {@code classification.molecularWeight}). Each level adds exactly one
 * segment, the collection's own {@link #name()}. No segment is ever an element's position in a collection: a name is a
 * metric tag, and a position would make a new time series for every element.
 */
public interface ConstraintCollection {

    String name();

    List<Constraint<?>> constraints();

    /**
     * Hands {@code found} every {@code wanted} constraint among those given and those below them, a parent before its
     * children, each named by its whole path below {@code prefix}. One pass, which compares and hashes nothing. A
     * constraint that is not wanted is not named, since naming copies it; what is below it is walked all the same.
     */
    static void walk(List<Constraint<?>> constraints, String prefix, Predicate<Constraint<?>> wanted,
                     Consumer<Constraint<?>> found) {
        for (Constraint<?> constraint : constraints) {
            if (wanted.test(constraint)) {
                found.accept(constraint.withName(prefix + constraint.name()));
            }
            if (constraint instanceof ConstraintCollection nested) {
                walk(nested.constraints(), prefix + constraint.name() + ".", wanted, found);
            }
        }
    }
}
