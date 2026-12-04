package com.naturalist.observability.metrics;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.SequencedMap;
import java.util.function.Consumer;

/**
 * One question asked of a {@link MetricsSource}: a source, the tag its counts are grouped by, the
 * tag values it is filtered to, and a window. Its parts come from {@link Source} and
 * {@link Window}, and a store translates it into its own query language; no query text crosses
 * the port.
 *
 * <p>It holds what it is given and never throws (C1; the metrics path degrades rather than
 * throws). {@link #invariants()} say what a valid question is, and a store's adapter observes them
 * and answers {@linkplain MetricsAnswer#unanswered() unanswered} for an invalid one: that check is
 * what keeps a tag nobody chose out of the store's query.
 *
 * @param source  what is counted
 * @param by      the tag counts are grouped by, one of the source's tags when valid
 * @param filters tag to value, in the order they were added; every tag one of the source's when
 *                valid. A null map is held as empty
 * @param window  how far back
 */
public record MetricsQuery(Source source, String by, SequencedMap<String, String> filters, Window window)
        implements ValueObject {

    /** Values in a ranking, largest first. */
    public static final int RANKED = 20;
    /** Values stacked in a timeline. */
    public static final int STACKED = 5;
    /** Series in a series listing. */
    public static final int SERIES = 100;

    private static final Observer observer = Observer.forClass(MetricsQuery.class);

    public MetricsQuery {
        SequencedMap<String, String> given = filters;
        observer.arguments("constructor", i -> i.notNull(given, "filters")).observe(Level.WARN);
        filters = Collections.unmodifiableSequencedMap(
                given == null ? new LinkedHashMap<>() : new LinkedHashMap<>(given));
    }

    /** The default question about a source: grouped by its default tag, unfiltered. */
    public static MetricsQuery of(Source source, Window window) {
        return new MetricsQuery(source, source == null ? null : source.defaultBy(), new LinkedHashMap<>(), window);
    }

    public MetricsQuery with(String tag, String value) {
        SequencedMap<String, String> next = new LinkedHashMap<>(filters);
        next.put(tag, value);
        return new MetricsQuery(source, by, next, window);
    }

    public MetricsQuery without(String tag) {
        SequencedMap<String, String> next = new LinkedHashMap<>(filters);
        next.remove(tag);
        return new MetricsQuery(source, by, next, window);
    }

    public MetricsQuery by(String tag) {
        return new MetricsQuery(source, tag, filters, window);
    }

    public MetricsQuery window(Window next) {
        return new MetricsQuery(source, by, filters, next);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return (Constraints c) -> c
                .notNull(source, "source")
                .notNull(by, "by")
                .notNull(window, "window")
                .isTrue(source == null || by == null || source.tags().contains(by), "byIsATag")
                .isTrue(!filters.containsKey(null), "filterKeysPresent")
                .isTrue(source == null || filters.containsKey(null)
                        || source.tags().containsAll(filters.keySet()), "filtersAreTags")
                .isTrue(!filters.containsValue(null), "filterValuesPresent");
    }
}
