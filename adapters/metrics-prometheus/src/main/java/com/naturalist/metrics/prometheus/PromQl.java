package com.naturalist.metrics.prometheus;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.MetricsQuery;
import com.naturalist.observability.metrics.Source;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

    /**
     * The top values of {@code by} by count over the window, leaving out those that counted
     * nothing; empty for an invalid query.
     */
    static Optional<String> ranking(MetricsQuery query) {
        if (observer.arguments("ranking", i -> i.valueObject(query, "query")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of("topk(%d, sum by (%s) (increase(%s[%s]))) > 0".formatted(MetricsQuery.RANKED,
                label(query.by()), selector(query.source(), query.filters()), range(query.window().length())));
    }

    /**
     * The top values of {@code by} by count per timeline bucket, for a range query stepped by the
     * bucket; empty for an invalid query.
     */
    static Optional<String> timeline(MetricsQuery query) {
        if (observer.arguments("timeline", i -> i.valueObject(query, "query")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of("topk(%d, sum by (%s) (increase(%s[%s])))".formatted(MetricsQuery.STACKED,
                label(query.by()), selector(query.source(), query.filters()), range(query.window().step())));
    }

    /** Every matching series with all the source's tags, counted over the window; empty for an invalid query. */
    static Optional<String> series(MetricsQuery query) {
        if (observer.arguments("series", i -> i.valueObject(query, "query")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        List<String> tags = query.source().tags().stream().map(PromQl::label).toList();
        return Optional.of("topk(%d, sum by (%s) (increase(%s[%s]))) > 0".formatted(MetricsQuery.SERIES,
                String.join(", ", tags), selector(query.source(), query.filters()), range(query.window().length())));
    }

    /**
     * The label to list and the series to list it over, for one of a source's tags; empty when the
     * source is missing or the tag is not one of its own.
     */
    static Optional<LabelQuery> tagValues(Source source, String tag) {
        boolean invalid = observer.arguments("tagValues", i -> i
                .notNull(source, "source")
                .notNull(tag, "tag")
                .isTrue(source != null && tag != null && source.tags().contains(tag), "tagIsSourceTag"))
                .observe(Level.WARN)
                .isNotValid();
        if (invalid) {
            return Optional.empty();
        }
        return Optional.of(new LabelQuery(label(tag), selector(source, Map.of())));
    }

    /** A PromQL range: {@code 150s}, {@code 86400s}, from a valid query's window. */
    private static String range(Duration length) {
        return length.toSeconds() + "s";
    }

    /** The source's series, fixed tags first, then the filters in the order they were added. */
    private static String selector(Source source, Map<String, String> filters) {
        List<String> matchers = new ArrayList<>();
        Stream.concat(source.fixedTags().entrySet().stream(), filters.entrySet().stream())
                .forEach(tag -> matchers.add(label(tag.getKey()) + "=\"" + escape(tag.getValue()) + "\""));
        return metric(source) + "{" + String.join(",", matchers) + "}";
    }

    /** A label to list ({@code class}) and the series selector to list it over. */
    record LabelQuery(String label, String match) {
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
    private static String label(String micrometerName) {
        return micrometerName.replace('.', '_');
    }

    /** A PromQL string literal's contents: backslash, double quote and newline escaped. */
    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
}
