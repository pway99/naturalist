package com.naturalist.observability.metrics;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * One series of a timeline: its labels and its points in time order.
 *
 * @param labels the series' labels, without {@code __name__}
 * @param values the points, oldest first
 */
public record MetricSeries(Map<String, String> labels, List<TimedValue> values) implements ValueObject {

    private static final Observer observer = Observer.forClass(MetricSeries.class);

    public MetricSeries {
        MethodObserver methodObserver = observer.forMethod("constructor");
        Map<String, String> given = labels;
        labels = methodObserver.arguments(i -> i
                .entries(given, "labels",
                        (c, tag) -> c.notNull(tag, "tag"),
                        (c, text) -> c.notNull(text, "value")))
                .observe(Level.WARN)
                .whenValid(() -> Collections.unmodifiableMap(new LinkedHashMap<>(given)))
                .otherwise(Map::of);
        values = methodObserver
                .validArguments(values, "values", Level.WARN, (i, value) -> i.notNull(value, "value"))
                .toList();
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
                .valueObjectCollection(values, "values");
    }
}
