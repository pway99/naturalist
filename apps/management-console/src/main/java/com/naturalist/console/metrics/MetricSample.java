package com.naturalist.console.metrics;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;

import java.util.Map;
import java.util.function.Consumer;

/**
 * One sample of an instant query: the series' labels and its value at the evaluation time.
 *
 * @param labels the series' labels, without {@code __name__}
 * @param value  the sample's value; finite when valid
 */
public record MetricSample(Map<String, String> labels, Double value) implements ValueObject {

    private static final Observer observer = Observer.forClass(MetricSample.class);

    public MetricSample {
        labels = Copies.map(labels);
    }

    /** The value of one label, or {@code (none)} when the series does not carry it. */
    public String label(String name) {
        observer.arguments("label", i -> i.notNull(name, "name")).throwWhenInvalid();
        return labels.getOrDefault(name, "(none)");
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return (Constraints c) -> c
                .notNull(value, "value")
                .isTrue(value, v -> Double.isFinite(v), "isFinite");
    }
}
