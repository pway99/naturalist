package com.naturalist.console.metrics;

import com.naturalist.observability.Level;
import com.naturalist.observability.MeterNames;
import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.Source;

import java.util.List;

/**
 * The severity vocabulary of the metrics page: the tag that carries severity for each source and
 * the fixed values it can take. A value from this vocabulary needs no check against the store.
 */
final class SeverityFilter {

    /** One severity button: what the viewer reads, and the tag value it filters on. */
    record Choice(String label, String value) {
    }

    private static final List<Choice> OBSERVATION_CHOICES = List.of(
            new Choice("ERROR", Level.ERROR.tagValue()),
            new Choice("WARN", Level.WARN.tagValue()),
            new Choice("INFO", Level.INFO.tagValue()));

    private static final List<Choice> REQUEST_CHOICES = List.of(
            new Choice("200", "SUCCESS"),
            new Choice("400", "CLIENT_ERROR"),
            new Choice("500", "SERVER_ERROR"));

    private static final Observer observer = Observer.forClass(SeverityFilter.class);

    private SeverityFilter() {
    }

    /** The tag that carries severity for the source; the observation tag when the source is missing. */
    static String tag(Source source) {
        boolean invalid = observer.arguments("tag", i -> i
                .notNull(source, "source"))
                .observe(Level.WARN)
                .isNotValid();
        if (invalid) {
            return MeterNames.LEVEL;
        }
        return source == Source.REQUESTS ? MeterNames.OUTCOME : MeterNames.LEVEL;
    }

    static List<Choice> choices(Source source) {
        boolean invalid = observer.arguments("choices", i -> i
                .notNull(source, "source"))
                .observe(Level.WARN)
                .isNotValid();
        if (invalid) {
            return List.of();
        }
        return source == Source.REQUESTS ? REQUEST_CHOICES : OBSERVATION_CHOICES;
    }

    static boolean isChoice(Source source, String tag, String value) {
        boolean invalid = observer.arguments("isChoice", i -> i
                .notNull(source, "source")
                .notNull(tag, "tag")
                .notNull(value, "value"))
                .observe(Level.WARN)
                .isNotValid();
        if (invalid) {
            return false;
        }
        return tag(source).equals(tag) && choices(source).stream().anyMatch(c -> c.value().equals(value));
    }
}
