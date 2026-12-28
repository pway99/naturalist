package com.naturalist.observability.constraints;

import com.naturalist.observability.Constraint;
import com.naturalist.observability.ConstraintCollection;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Constraint for a {@link Map}: the map reference is non-null, and every key and every value passes its own check. What
 * a null key or value reports is up to that check. As in {@link ObservableCollectionConstraint}, only the checks that
 * fail are returned, once for each name however many entries fail them. An empty map is valid.
 */
public record EntriesConstraint<K, V>(
        Map<K, V> value,
        String name,
        BiConsumer<Constraints, K> keyCheck,
        BiConsumer<Constraints, V> valueCheck
) implements Constraint<Map<K, V>>, ConstraintCollection {

    @Override
    public boolean isValid() {
        return value != null;
    }

    @Override
    public List<Constraint<?>> constraints() {
        if (value == null) {
            return List.of();
        }
        InvalidByName invalid = new InvalidByName();
        value.forEach((key, held) -> {
            invalid.check(c -> keyCheck.accept(c, key));
            invalid.check(c -> valueCheck.accept(c, held));
        });
        return invalid.constraints();
    }

    @Override
    public EntriesConstraint<K, V> withName(String name) {
        return new EntriesConstraint<>(value, name, keyCheck, valueCheck);
    }
}
