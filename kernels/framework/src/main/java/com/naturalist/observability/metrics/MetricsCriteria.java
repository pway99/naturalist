package com.naturalist.observability.metrics;

import com.naturalist.ddd.Criteria;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.function.Consumer;

/**
 * One question asked of a {@link MetricsSource}: a source, the tag its counts are grouped by, the
 * tag values it is filtered to, the tag values it leaves out, and a window. Its parts come from {@link Source} and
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
 * @param hidden  tag to the value prefixes whose series are left out of every answer, so a
 *                caller can keep series from a viewer who may not see them; every tag one of the
 *                source's and every prefix non-empty when valid. A null map is held as empty
 */
public record MetricsCriteria(Source source, String by, SequencedMap<String, String> filters, Window window,
                              SequencedMap<String, List<String>> hidden)
        implements Criteria {

    /** Values in a ranking, largest first. */
    public static final int RANKED = 20;
    /** Values stacked in a timeline. */
    public static final int STACKED = 5;
    /** Series in a series listing. */
    public static final int SERIES = 100;

    private static final Observer observer = Observer.forClass(MetricsCriteria.class);

    public MetricsCriteria {
        SequencedMap<String, String> given = filters;
        SequencedMap<String, List<String>> givenHidden = hidden;
        MethodObserver methodObserver = observer.forMethod("constructor");
        filters = Collections.unmodifiableSequencedMap(methodObserver.arguments(i -> i
                .notNull(given, "filters"))
                .observe(Level.WARN)
                .whenValid(() -> new LinkedHashMap<>(given))
                .otherwise(LinkedHashMap::new));
        hidden = Collections.unmodifiableSequencedMap(methodObserver.arguments(i -> i
                .notNull(givenHidden, "hidden"))
                .observe(Level.WARN)
                .whenValid(() -> copyOf(givenHidden))
                .otherwise(LinkedHashMap::new));
    }

    /** A null list is held as an empty one; null prefixes stay, for {@link #invariants()} to name. */
    private static LinkedHashMap<String, List<String>> copyOf(SequencedMap<String, List<String>> hidden) {
        LinkedHashMap<String, List<String>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : hidden.entrySet()) {
            copy.put(entry.getKey(), entry.getValue() == null
                    ? List.of() : Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        return copy;
    }

    /** As {@link #MetricsCriteria(Source, String, SequencedMap, Window, SequencedMap)}, hiding nothing. */
    public MetricsCriteria(Source source, String by, SequencedMap<String, String> filters, Window window) {
        this(source, by, filters, window, new LinkedHashMap<>());
    }

    /** The default question about a source: grouped by its default tag, unfiltered. */
    public static MetricsCriteria of(Source source, Window window) {
        return new MetricsCriteria(source, source == null ? null : source.defaultBy(), new LinkedHashMap<>(), window);
    }

    public MetricsCriteria with(String tag, String value) {
        if (observer.arguments("with", i -> i
                .notNull(tag, "tag")
                .notNull(value, "value"))
                .observe(Level.WARN)
                .isNotValid()) {
            return unanswerable();
        }
        SequencedMap<String, String> next = new LinkedHashMap<>(filters);
        next.put(tag, value);
        return new MetricsCriteria(source, by, next, window, hidden);
    }

    public MetricsCriteria without(String tag) {
        if (observer.arguments("without", i -> i
                .notNull(tag, "tag"))
                .observe(Level.WARN)
                .isNotValid()) {
            return unanswerable();
        }
        SequencedMap<String, String> next = new LinkedHashMap<>(filters);
        next.remove(tag);
        return new MetricsCriteria(source, by, next, window, hidden);
    }

    public MetricsCriteria by(String tag) {
        return new MetricsCriteria(source, tag, filters, window, hidden);
    }

    public MetricsCriteria window(Window next) {
        return new MetricsCriteria(source, by, filters, next, hidden);
    }

    /** This question, leaving out every series whose {@code tag} value starts with {@code prefix}. */
    public MetricsCriteria hiding(String tag, String prefix) {
        if (observer.arguments("hiding", i -> i
                .notNull(tag, "tag")
                .notNull(prefix, "prefix"))
                .observe(Level.WARN)
                .isNotValid()) {
            return unanswerable();
        }
        SequencedMap<String, List<String>> next = new LinkedHashMap<>(hidden);
        List<String> prefixes = new ArrayList<>(next.getOrDefault(tag, List.of()));
        prefixes.add(prefix);
        next.put(tag, prefixes);
        return new MetricsCriteria(source, by, filters, window, next);
    }

    /**
     * This question without its source, so that no store answers it. It is what a narrowing without its tag or value
     * leads to: the question as it was could show what the caller meant to hide.
     */
    private MetricsCriteria unanswerable() {
        return new MetricsCriteria(null, by, filters, window, hidden);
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
                .isTrue(!filters.containsValue(null), "filterValuesPresent")
                .isTrue(!hidden.containsKey(null), "hiddenKeysPresent")
                .isTrue(source == null || hidden.containsKey(null)
                        || source.tags().containsAll(hidden.keySet()), "hiddenAreTags")
                .isTrue(hidden.values().stream().flatMap(List::stream)
                        .allMatch(p -> p != null && !p.isEmpty()), "hiddenPrefixesPresent");
    }
}
