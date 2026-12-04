package com.naturalist.metrics.prometheus;

import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.MetricsQuery;
import com.naturalist.observability.metrics.Source;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The one place PromQL is built, from a {@link MetricsQuery}'s validated parts and Prometheus's
 * spelling of Micrometer's names: dots become underscores, a counter's count is {@code _total}
 * and a timer's {@code _seconds_count}. Filter values are the only free text, and they are
 * escaped here.
 */
final class PromQl {

    private static final Observer observer = Observer.forClass(PromQl.class);

    private PromQl() {
    }

    /** The top values of {@code by} by count over the window, leaving out those that counted nothing. */
    static String ranking(MetricsQuery query) {
        observer.arguments("ranking", i -> i.notNull(query, "query")).throwWhenInvalid();
        return "topk(%d, sum by (%s) (increase(%s[%s]))) > 0".formatted(MetricsQuery.RANKED,
                label(query.by()), selector(query.source(), query.filters()), range(query.window().length()));
    }

    /** The top values of {@code by} by count per timeline bucket, for a range query stepped by the bucket. */
    static String timeline(MetricsQuery query) {
        observer.arguments("timeline", i -> i.notNull(query, "query")).throwWhenInvalid();
        return "topk(%d, sum by (%s) (increase(%s[%s])))".formatted(MetricsQuery.STACKED,
                label(query.by()), selector(query.source(), query.filters()), range(query.window().step()));
    }

    /** Every matching series with all the source's tags, counted over the window. */
    static String series(MetricsQuery query) {
        observer.arguments("series", i -> i.notNull(query, "query")).throwWhenInvalid();
        List<String> tags = query.source().tags().stream().map(PromQl::label).toList();
        return "topk(%d, sum by (%s) (increase(%s[%s]))) > 0".formatted(MetricsQuery.SERIES,
                String.join(", ", tags), selector(query.source(), query.filters()), range(query.window().length()));
    }

    /** The source's series, fixed tags first, then the filters in the order they were added. */
    static String selector(Source source, Map<String, String> filters) {
        observer.arguments("selector", i -> i
                .notNull(source, "source")
                .notNull(filters, "filters")
                .isTrue(filters == null || filters.entrySet().stream()
                        .allMatch(e -> e.getKey() != null && e.getValue() != null), "filterEntriesPresent"))
                .throwWhenInvalid();
        List<String> matchers = new ArrayList<>();
        Stream.concat(source.fixedTags().entrySet().stream(), filters.entrySet().stream())
                .forEach(tag -> matchers.add(label(tag.getKey()) + "=\"" + escape(tag.getValue()) + "\""));
        return metric(source) + "{" + String.join(",", matchers) + "}";
    }

    /** The series Prometheus stores a source's count under. */
    private static String metric(Source source) {
        String name = label(source.meter());
        return switch (source.meterType()) {
            case COUNTER -> name + "_total";
            case TIMER -> name + "_seconds_count";
        };
    }

    /** A Micrometer name as a Prometheus label or metric name. */
    static String label(String micrometerName) {
        observer.arguments("label", i -> i.notBlank(micrometerName, "micrometerName")).throwWhenInvalid();
        return micrometerName.replace('.', '_');
    }

    /** A PromQL range: {@code 150s}, {@code 86400s}. */
    static String range(Duration length) {
        observer.arguments("range", i -> i.notNull(length, "length")).throwWhenInvalid();
        return length.toSeconds() + "s";
    }

    /** A PromQL string literal's contents: backslash, double quote and newline escaped. */
    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
}
