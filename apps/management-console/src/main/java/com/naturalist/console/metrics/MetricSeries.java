package com.naturalist.console.metrics;

import java.util.List;
import java.util.Map;

/**
 * One series of a range query: its labels and its points in time order.
 *
 * @param labels the series' labels, without {@code __name__}
 * @param values the points, oldest first
 */
public record MetricSeries(Map<String, String> labels, List<TimedValue> values) {

    public MetricSeries {
        labels = Map.copyOf(labels);
        values = List.copyOf(values);
    }

    /** The value of one label, or {@code (none)} when the series does not carry it. */
    public String label(String name) {
        return labels.getOrDefault(name, "(none)");
    }
}
