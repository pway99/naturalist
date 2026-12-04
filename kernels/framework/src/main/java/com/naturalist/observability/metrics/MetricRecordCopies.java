package com.naturalist.observability.metrics;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Copies a list or map handed to one of this package's records when the record is built
 * ({@link MetricsAnswer#rows()}, {@link MetricSample#labels()}, {@link MetricSeries#labels()} and
 * {@link MetricSeries#values()}). The copy is unmodifiable and holds no nulls: a null list or map
 * becomes empty, and null elements (a map's null keys and values) are left out. The records never
 * throw on construction (C1), so what is dropped is observed at WARN instead (M1); each record's
 * {@code invariants()} states what a consumer may rely on. Package-private: it serves these
 * records, not the app.
 */
final class MetricRecordCopies {

    private static final Observer observer = Observer.forClass(MetricRecordCopies.class);

    private MetricRecordCopies() {
    }

    static <T> List<T> list(List<T> values) {
        observer.arguments("list", i -> i
                .notNull(values, "values")
                .noNullElements(values == null ? List.of() : values, "values"))
                .observe(Level.WARN);
        if (values == null) {
            return List.of();
        }
        return values.stream().filter(Objects::nonNull).toList();
    }

    static Map<String, String> map(Map<String, String> values) {
        observer.arguments("map", i -> i
                .notNull(values, "values")
                .isTrue(values == null || values.entrySet().stream()
                        .allMatch(e -> e.getKey() != null && e.getValue() != null), "noNullEntries"))
                .observe(Level.WARN);
        if (values == null) {
            return Map.of();
        }
        Map<String, String> copy = new LinkedHashMap<>();
        values.forEach((key, value) -> {
            if (key != null && value != null) {
                copy.put(key, value);
            }
        });
        return Collections.unmodifiableMap(copy);
    }
}
