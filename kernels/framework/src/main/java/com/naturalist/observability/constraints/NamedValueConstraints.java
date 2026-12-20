package com.naturalist.observability.constraints;

import com.naturalist.ddd.NamedValue;
import com.naturalist.observability.Constraint;

import java.util.Collection;
import java.util.function.Function;

/**
 * Observability constraint for {@link NamedValue} fields.
 * <p>
 * Delegates validity to {@link NamedValue#isValid()}, consistent with how
 * {@link EntityNameConstraints} handles its field type. The container that owns the
 * field declares the constraint via {@code Constraints#namedValue(...)}; the named
 * value itself is not {@code Observable}.
 */
public interface NamedValueConstraints {

    record NamedValueConstraint<O, V extends NamedValue<?>>(
            O o,
            Function<O, V> valueFunction,
            String name
    ) implements Constraint<V> {

        @Override
        public V value() {
            return valueFunction.apply(o);
        }

        @Override
        public boolean isValid() {
            V v = valueFunction.apply(o);
            return v != null && v.isValid();
        }

        public NamedValueConstraint<O, V> withName(String name) {
            return new NamedValueConstraint<>(o, valueFunction, name);
        }
    }

    record NamedValueOrNullConstraint<O, V extends NamedValue<?>>(
            O o,
            Function<O, V> valueFunction,
            String name
    ) implements Constraint<V> {

        @Override
        public V value() {
            return o == null ? null : valueFunction.apply(o);
        }

        @Override
        public boolean isValid() {
            V v = value();
            return v == null || v.isValid();
        }

        public NamedValueOrNullConstraint<O, V> withName(String name) {
            return new NamedValueOrNullConstraint<>(o, valueFunction, name);
        }
    }

    record NamedValueCollectionConstraint<V extends NamedValue<?>>(
            Collection<V> value,
            String name
    ) implements Constraint<Collection<V>> {

        @Override
        public boolean isValid() {
            if (value == null) {
                return false;
            }
            for (V v : value) {
                if (v == null || v.isNotValid()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public NamedValueCollectionConstraint<V> withName(String name) {
            return new NamedValueCollectionConstraint<>(value, name);
        }
    }
}