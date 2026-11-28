package com.naturalist.observability.constraints;

import com.naturalist.observability.Constraint;

import java.util.Collection;
import java.util.Objects;
import java.util.function.Function;

/**
 * Asserts a collection holds no null element. A null collection passes, and so does an
 * empty one: pair it with {@code notNull} or {@code notEmpty} when the collection itself is
 * required. A Dbo maps a stored enum constant it does not know to null (C1), so this is the
 * check that catches one in a set of enums.
 * <p>
 * Walks the collection rather than calling {@code contains(null)}, which an immutable
 * {@code List.of} / {@code Set.of} answers with a {@link NullPointerException}.
 */
public record NoNullElementsConstraint<T, C extends Collection<?>>(
        T o,
        Function<T, C> valueFunction,
        String name
) implements Constraint<C> {

    @Override
    public C value() {
        return o == null ? null : valueFunction.apply(o);
    }

    @Override
    public boolean isValid() {
        C c = value();
        return c == null || c.stream().noneMatch(Objects::isNull);
    }

    @Override
    public NoNullElementsConstraint<T, C> withName(String name) {
        return new NoNullElementsConstraint<>(o, valueFunction, name);
    }
}
