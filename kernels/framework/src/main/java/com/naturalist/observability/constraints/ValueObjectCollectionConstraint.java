package com.naturalist.observability.constraints;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraint;
import com.naturalist.observability.ConstraintCollection;
import com.naturalist.observability.Constraints;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Constraint for a {@link Collection} of {@link ValueObject} elements — the canonical
 * encoding of "this field is a non-null collection of value objects, and each element's
 * own invariants must hold."
 * <p>
 * Acts as both:
 * <ul>
 *   <li>a leaf {@link Constraint} asserting the collection reference is non-null
 *       (null fails; empty is valid — use {@code notEmpty} alongside when empty is
 *       illegal), and</li>
 *   <li>a {@link ConstraintCollection} exposing each element's own
 *       {@link ValueObject#invariants()} so the graph walker descends into every
 *       element. As in {@link ObservableCollectionConstraint}, only the checks that fail
 *       are returned, once for each name however many elements fail them, and no
 *       element's position enters the name ({@code windows.onset}).</li>
 * </ul>
 */
public record ValueObjectCollectionConstraint<O, V extends ValueObject>(
        O o,
        Function<O, Collection<V>> valueFunction,
        String name
) implements Constraint<Collection<V>>, ConstraintCollection {

    @Override
    public Collection<V> value() {
        return o == null ? null : valueFunction.apply(o);
    }

    @Override
    public boolean isValid() {
        if (o == null) {
            return false;
        }
        Collection<V> collection = valueFunction.apply(o);
        if (collection == null) {
            return false;
        }
        for (V element : collection) {
            if (element == null) {
                return false;
            }
        }
        return true;
    }

    @Override
    public List<Constraint<?>> constraints() {
        if (o == null) {
            return List.of();
        }
        Collection<V> collection = valueFunction.apply(o);
        if (collection == null) {
            return List.of();
        }
        InvalidByName invalid = new InvalidByName();
        for (V element : collection) {
            if (element != null) {
                @SuppressWarnings({"unchecked", "rawtypes"})
                Consumer<Constraints> invariants = (Consumer) element.invariants();
                invalid.check(invariants);
            }
        }
        return invalid.constraints();
    }

    @Override
    public ValueObjectCollectionConstraint<O, V> withName(String name) {
        return new ValueObjectCollectionConstraint<>(o, valueFunction, name);
    }
}
