package com.naturalist.observability.metrics;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * One counted value: the labels it was counted under, and the count.
 *
 * @param labels the series' labels, without {@code __name__}
 * @param value  the sample's value; finite when valid
 */
public record MetricSample(Map<String, String> labels, Double value) implements ValueObject {

    private static final Observer observer = Observer.forClass(MetricSample.class);

    public MetricSample {
        Map<String, String> given = labels;
        labels = observer.arguments("constructor", i -> i
                .entries(given, "labels",
                        (c, tag) -> c.notNull(tag, "tag"),
                        (c, text) -> c.notNull(text, "value")))
                .observe(Level.WARN)
                .whenValid(() -> Collections.unmodifiableMap(new LinkedHashMap<>(given)))
                .otherwise(Map::of);
    }

    /** The value of one label, or {@code (none)} when the series does not carry it or no name is given. */
    public String label(String name) {
        if (observer.arguments("label", i -> i.notNull(name, "name")).observe(Level.WARN).isNotValid()) {
            return "(none)";
        }
        return labels.getOrDefault(name, "(none)");
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return (Constraints c) -> c
                .notNull(labels, "labels")
                .notNull(value, "value")
                .isTrue(value, v -> Double.isFinite(v), "isFinite");
    }
}
