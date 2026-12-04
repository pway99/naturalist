package com.naturalist.observability.metrics;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * One health reading: how much of something is in use against how much there can be.
 *
 * @param label what is measured, e.g. {@code JVM heap} or a disk path
 * @param used  how much is in use; finite and not negative when valid
 * @param limit the most there can be, 0 when unknown; finite and not negative when valid
 * @param bytes whether the values are bytes rather than plain counts
 */
public record Gauge(String label, Double used, Double limit, Boolean bytes) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return (Constraints c) -> c
                .notBlank(label, "label")
                .atLeast(used, 0.0, "used")
                .isTrue(used, v -> Double.isFinite(v), "usedIsFinite")
                .atLeast(limit, 0.0, "limit")
                .isTrue(limit, v -> Double.isFinite(v), "limitIsFinite")
                .notNull(bytes, "bytes");
    }
}
