package com.naturalist.console.metrics;

import java.util.Map;

/**
 * One sample of an instant query: the series' labels and its value at the evaluation time.
 *
 * @param labels the series' labels, without {@code __name__}
 * @param value  the sample's value, always finite
 */
public record MetricSample(Map<String, String> labels, double value) {

    public MetricSample {
        labels = Map.copyOf(labels);
    }

    /** The value of one label, or {@code (none)} when the series does not carry it. */
    public String label(String name) {
        return labels.getOrDefault(name, "(none)");
    }
}
