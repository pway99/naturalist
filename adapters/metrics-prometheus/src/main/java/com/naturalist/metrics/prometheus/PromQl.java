package com.naturalist.metrics.prometheus;

import com.naturalist.ddd.Criteria;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.MetricsCriteria;
import com.naturalist.observability.metrics.Source;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * The one place PromQL is built, from a {@link MetricsCriteria}'s validated parts and Prometheus's
 * spelling of Micrometer's names: dots become underscores, a counter's count is {@code _total}
 * and a timer's {@code _seconds_count}. Filter values and hidden prefixes are the only free
 * text, and they are escaped here.
 */
final class PromQl {

    private static final Observer observer = Observer.forClass(PromQl.class);

    private PromQl() {
    }

    /**
     * The top values of {@code by} by count over the window, leaving out those that counted
     * nothing; empty for invalid criteria.
     */
    static Optional<String> ranking(MetricsCriteria criteria) {
        if (observer.arguments("ranking", i -> i.criteria(criteria, "criteria")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of("topk(%d, sum by (%s) (%s)) > 0".formatted(MetricsCriteria.RANKED,
                label(criteria.by()), counted(selector(criteria), range(criteria.window().length()))));
    }

    /**
     * The top values of {@code by} by count per timeline bucket, for a range query stepped by the
     * bucket; empty for invalid criteria.
     */
    static Optional<String> timeline(MetricsCriteria criteria) {
        if (observer.arguments("timeline", i -> i.criteria(criteria, "criteria")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of("topk(%d, sum by (%s) (%s))".formatted(MetricsCriteria.STACKED,
                label(criteria.by()), counted(selector(criteria), range(criteria.window().step()))));
    }

    /** Every matching series with all the source's tags, counted over the window; empty for invalid criteria. */
    static Optional<String> series(MetricsCriteria criteria) {
        if (observer.arguments("series", i -> i.criteria(criteria, "criteria")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        List<String> tags = criteria.source().tags().stream().map(PromQl::label).toList();
        return Optional.of("topk(%d, sum by (%s) (%s)) > 0".formatted(MetricsCriteria.SERIES,
                String.join(", ", tags), counted(selector(criteria), range(criteria.window().length()))));
    }

    /**
     * The label to list and the series to list it over, for one of the criteria's source's tags: the
     * source's fixed tags and the criteria's hidden prefixes, not its filters. Empty when the criteria are
     * invalid or the tag is not one of its source's.
     */
    static Optional<LabelCriteria> tagValues(MetricsCriteria criteria, String tag) {
        boolean invalid = observer.arguments("tagValues", i -> i
                .criteria(criteria, "criteria")
                .notNull(tag, "tag")
                .isTrue(criteria != null && criteria.source() != null && tag != null
                        && criteria.source().tags().contains(tag), "tagIsSourceTag"))
                .observe(Level.WARN)
                .isNotValid();
        if (invalid) {
            return Optional.empty();
        }
        return Optional.of(new LabelCriteria(label(tag),
                selector(criteria.source(), Map.of(), criteria.hidden())));
    }

    /**
     * What each series counted over the range. {@code increase} needs a sample from before the count
     * went up, so a series first seen inside the range (a failure never seen before, or not since the
     * last restart) would count nothing until it happened again; such a series adds its first value,
     * which is what it counted from zero. A series with one sample has no {@code increase} at all,
     * hence the {@code or}s. Micrometer's counters carry no created timestamp, so Prometheus cannot
     * add the zero itself.
     */
    private static String counted(String selector, String range) {
        String increase = "increase(%s[%s])".formatted(selector, range);
        String born = "(min_over_time(%s[%s]) unless %s offset %s)".formatted(selector, range, selector, range);
        return "(%s + %s) or %s or %s".formatted(increase, born, increase, born);
    }

    /** A PromQL range: {@code 150s}, {@code 86400s}, from a valid query's window. */
    private static String range(Duration length) {
        return length.toSeconds() + "s";
    }

    /** A valid query's series. */
    private static String selector(MetricsCriteria criteria) {
        return selector(criteria.source(), criteria.filters(), criteria.hidden());
    }

    /**
     * The source's series, fixed tags first, then the filters in the order they were added, then
     * one negative match per hidden tag, which leaves out every value starting with one of its
     * prefixes (Prometheus anchors the regex at both ends).
     */
    private static String selector(Source source, Map<String, String> filters, Map<String, List<String>> hidden) {
        List<String> matchers = new ArrayList<>();
        Stream.concat(source.fixedTags().entrySet().stream(), filters.entrySet().stream())
                .forEach(tag -> matchers.add(label(tag.getKey()) + "=\"" + escape(tag.getValue()) + "\""));
        hidden.forEach((tag, prefixes) -> {
            if (!prefixes.isEmpty()) {
                String alternatives = String.join("|", prefixes.stream().map(PromQl::literal).toList());
                matchers.add(label(tag) + "!~\"" + escape("(?:" + alternatives + ").*") + "\"");
            }
        });
        return metric(source) + "{" + String.join(",", matchers) + "}";
    }

    /** A regular-expression literal: every RE2 metacharacter backslash-escaped. */
    private static String literal(String text) {
        StringBuilder quoted = new StringBuilder();
        for (char c : text.toCharArray()) {
            if ("\\.+*?()|[]{}^$".indexOf(c) >= 0) {
                quoted.append('\\');
            }
            quoted.append(c);
        }
        return quoted.toString();
    }

    /** A label to list ({@code class}) and the series selector to list it over. */
    record LabelCriteria(String label, String match) implements Criteria {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(label, "label")
                    .notBlank(match, "match");
        }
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
