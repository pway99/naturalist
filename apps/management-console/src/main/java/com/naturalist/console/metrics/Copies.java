package com.naturalist.console.metrics;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Null-tolerant immutable copies for the metrics records, which hold what they were given and
 * never throw on construction (C1): a null collection becomes empty and null entries are left
 * out. What is dropped is observed at WARN first, as a container constructor does (M1); each
 * record's {@code invariants()} states what a consumer may rely on.
 */
final class Copies {

    private static final Observer observer = Observer.forClass(Copies.class);

    private Copies() {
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
