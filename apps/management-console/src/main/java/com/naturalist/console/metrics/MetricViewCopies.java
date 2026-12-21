package com.naturalist.console.metrics;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * Copies a list handed to one of the metrics page's view records when the record is built
 * ({@link ExplorerView#messages()}, {@link RankedBars#bars()} and {@link StackedTimeline}'s
 * lists). The copy is unmodifiable and holds no nulls: a null list becomes empty and null
 * elements are left out. The records never throw on construction (C1), so what is dropped is
 * observed at WARN instead (M1). Package-private: it serves these records, not the app.
 */
final class MetricViewCopies {

    private static final Observer observer = Observer.forClass(MetricViewCopies.class);

    private MetricViewCopies() {
    }

    static <T> List<T> list(List<T> values) {
        return observer.arguments("list", i -> i
                .notNull(values, "values")
                .noNullElements(values, "values"))
                .observe(Level.WARN)
                .whenValid(() -> List.copyOf(values))
                .otherwise(() -> withoutNulls(values));
    }

    private static <T> List<T> withoutNulls(@Nullable List<T> values) {
        return values == null ? List.of() : values.stream().filter(Objects::nonNull).toList();
    }
}
