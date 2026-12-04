package com.naturalist.observability.metrics;

import com.naturalist.observability.Observer;

import java.util.LinkedHashMap;
import java.util.SequencedMap;

/**
 * One question asked of a {@link MetricsSource}: a source, the tag its counts are grouped by, the
 * tag values it is filtered to, and a window. Its parts come from {@link Source} and
 * {@link Window}, and a store translates it into its own query language; no query text crosses
 * the port.
 *
 * @param source  what is counted
 * @param by      the tag counts are grouped by, one of the source's tags
 * @param filters tag to value, in the order they were added; every tag one of the source's
 * @param window  how far back
 */
public record MetricsQuery(Source source, String by, SequencedMap<String, String> filters, Window window) {

    /** Values in a ranking, largest first. */
    public static final int RANKED = 20;
    /** Values stacked in a timeline. */
    public static final int STACKED = 5;
    /** Series in a series listing. */
    public static final int SERIES = 100;

    private static final Observer observer = Observer.forClass(MetricsQuery.class);

    /**
     * Throws on a part that is not one of the source's tags. A store builds its query from these
     * parts, so this record is the guard that keeps a tag name nobody chose out of it: it refuses
     * rather than holding an invalid question.
     */
    public MetricsQuery {
        SequencedMap<String, String> given = filters;
        observer.arguments("constructor", i -> i
                .notNull(source, "source")
                .notNull(by, "by")
                .notNull(given, "filters")
                .notNull(window, "window")
                .isTrue(source == null || by == null || source.tags().contains(by), "byIsATag")
                .isTrue(given == null || !given.containsKey(null), "filterKeysPresent")
                .isTrue(source == null || given == null || given.containsKey(null)
                        || source.tags().containsAll(given.keySet()), "filtersAreTags")
                .isTrue(given == null || !given.containsValue(null), "filterValuesPresent"))
                .throwWhenInvalid();
        filters = new LinkedHashMap<>(filters);
    }

    public static MetricsQuery of(Source source, Window window) {
        observer.arguments("of", i -> i
                .notNull(source, "source")
                .notNull(window, "window"))
                .throwWhenInvalid();
        return new MetricsQuery(source, source.defaultBy(), new LinkedHashMap<>(), window);
    }

    public MetricsQuery with(String tag, String value) {
        observer.arguments("with", i -> i
                .notNull(tag, "tag")
                .notNull(value, "value"))
                .throwWhenInvalid();
        SequencedMap<String, String> next = new LinkedHashMap<>(filters);
        next.put(tag, value);
        return new MetricsQuery(source, by, next, window);
    }

    public MetricsQuery without(String tag) {
        observer.arguments("without", i -> i.notNull(tag, "tag")).throwWhenInvalid();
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
}
