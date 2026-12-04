package com.naturalist.console.metrics;

import java.util.List;

/**
 * What a metrics query answered: its rows, or that the metrics store did not answer at all.
 * An answered query may have no rows (nothing happened in the window); an unanswered one
 * always has none.
 *
 * @param rows     the rows, empty when unanswered
 * @param answered whether the metrics store answered
 * @param <T>      the row type
 */
public record MetricsAnswer<T>(List<T> rows, boolean answered) {

    public MetricsAnswer {
        rows = List.copyOf(rows);
    }

    public static <T> MetricsAnswer<T> of(List<T> rows) {
        return new MetricsAnswer<>(rows, true);
    }

    public static <T> MetricsAnswer<T> unanswered() {
        return new MetricsAnswer<>(List.of(), false);
    }
}
