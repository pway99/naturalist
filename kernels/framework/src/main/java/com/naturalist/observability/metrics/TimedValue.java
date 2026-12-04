package com.naturalist.observability.metrics;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * One point of a range series.
 *
 * @param at    the evaluation time
 * @param value the value there; finite when valid
 */
public record TimedValue(Instant at, Double value) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return (Constraints c) -> c
                .notNull(at, "at")
                .notNull(value, "value")
                .isTrue(value, v -> Double.isFinite(v), "isFinite");
    }
}
