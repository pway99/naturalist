package com.naturalist.observability.metrics;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.function.Consumer;

/**
 * What a metrics query answered: its rows, or that the metrics store did not answer at all.
 * An answered query may have no rows (nothing happened in the window); an unanswered one
 * always has none.
 *
 * @param rows     the rows, empty when unanswered
 * @param answered whether the metrics store answered
 * @param <T>      the row type
 */
public record MetricsAnswer<T>(List<T> rows, Boolean answered) implements ValueObject {

    public MetricsAnswer {
        rows = MetricRecordCopies.list(rows);
    }

    public static <T> MetricsAnswer<T> of(List<T> rows) {
        return new MetricsAnswer<>(rows, true);
    }

    public static <T> MetricsAnswer<T> unanswered() {
        return new MetricsAnswer<>(List.of(), false);
    }

    /** Whether the store answered; a missing flag reads as not answered. */
    public boolean isAnswered() {
        return Boolean.TRUE.equals(answered);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return (Constraints c) -> c
                .notNull(answered, "answered")
                .isTrue(isAnswered() || rows.isEmpty(), "unansweredHasNoRows");
    }
}
