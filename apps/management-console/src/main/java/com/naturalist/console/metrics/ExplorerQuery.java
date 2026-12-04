package com.naturalist.console.metrics;

import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.SequencedMap;

/**
 * One question the metrics page asks: a source, the tag its counts are grouped by, the tag
 * values it is filtered to, and a window. The only place PromQL is built. Its parts come from
 * {@link Source} and {@link Window}; filter values are escaped here and checked against
 * Prometheus's own label values before a query is made ({@link MetricsExplorer}).
 *
 * @param source  what is counted
 * @param by      the tag counts are grouped by, one of the source's tags
 * @param filters tag to value, in the order they were added; every tag one of the source's
 * @param window  how far back
 */
public record ExplorerQuery(Source source, String by, SequencedMap<String, String> filters, Window window) {

    /** Bars in the ranking. */
    public static final int RANKED = 20;
    /** Series stacked in the timeline. */
    public static final int STACKED = 5;
    /** Rows in the series table. */
    public static final int SERIES = 100;

    private static final Observer observer = Observer.forClass(ExplorerQuery.class);

    /**
     * Throws on a part that is not one of the source's tags. This record is the guard that keeps
     * unchecked tag names out of PromQL, so it refuses rather than holding an invalid query.
     */
    public ExplorerQuery {
        SequencedMap<String, String> given = filters;
        observer.arguments("constructor", i -> i
                .notNull(source, "source")
                .notNull(by, "by")
                .notNull(given, "filters")
                .notNull(window, "window")
                .isTrue(source == null || source.tags().contains(by), "byIsATag")
                .isTrue(source == null || given == null
                        || source.tags().containsAll(given.keySet()), "filtersAreTags")
                .isTrue(given == null || !given.containsValue(null), "filterValuesPresent"))
                .throwWhenInvalid();
        filters = new LinkedHashMap<>(filters);
    }

    public static ExplorerQuery of(Source source, Window window) {
        observer.arguments("of", i -> i
                .notNull(source, "source")
                .notNull(window, "window"))
                .throwWhenInvalid();
        return new ExplorerQuery(source, source.defaultBy(), new LinkedHashMap<>(), window);
    }

    /** The top tag values by count over the window. */
    public String ranking() {
        return "topk(%d, sum by (%s) (increase(%s[%s]))) > 0"
                .formatted(RANKED, by, selector(), window.key());
    }

    /** The top tag values' counts per timeline bucket. */
    public String timeline() {
        return "topk(%d, sum by (%s) (increase(%s[%s])))"
                .formatted(STACKED, by, selector(), window.stepPromQl());
    }

    /** Every matching series with all the source's tags, counted over the window. */
    public String series() {
        return "topk(%d, sum by (%s) (increase(%s[%s]))) > 0"
                .formatted(SERIES, String.join(", ", source.tags()), selector(), window.key());
    }

    public ExplorerQuery with(String tag, String value) {
        observer.arguments("with", i -> i
                .notNull(tag, "tag")
                .notNull(value, "value"))
                .throwWhenInvalid();
        SequencedMap<String, String> next = new LinkedHashMap<>(filters);
        next.put(tag, value);
        return new ExplorerQuery(source, by, next, window);
    }

    public ExplorerQuery without(String tag) {
        observer.arguments("without", i -> i.notNull(tag, "tag")).throwWhenInvalid();
        SequencedMap<String, String> next = new LinkedHashMap<>(filters);
        next.remove(tag);
        return new ExplorerQuery(source, by, next, window);
    }

    public ExplorerQuery by(String tag) {
        return new ExplorerQuery(source, tag, filters, window);
    }

    public ExplorerQuery window(Window next) {
        return new ExplorerQuery(source, by, filters, next);
    }

    /** A PromQL string literal's contents: backslash, double quote and newline escaped. */
    public static String escape(String value) {
        observer.arguments("escape", i -> i.notNull(value, "value")).throwWhenInvalid();
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }

    private String selector() {
        List<String> matchers = new ArrayList<>();
        if (!source.fixedSelector().isEmpty()) {
            matchers.add(source.fixedSelector());
        }
        matchers.addAll(filters.entrySet().stream()
                .map(f -> f.getKey() + "=\"" + escape(f.getValue()) + "\"")
                .toList());
        return source.metric() + "{" + String.join(",", matchers) + "}";
    }
}
