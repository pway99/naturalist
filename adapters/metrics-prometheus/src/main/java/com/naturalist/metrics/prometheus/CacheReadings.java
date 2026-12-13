package com.naturalist.metrics.prometheus;

import com.naturalist.observability.Level;
import com.naturalist.observability.MeterNames;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.CacheReading;
import com.naturalist.observability.metrics.MetricSample;
import com.naturalist.observability.metrics.MetricsAnswer;
import com.naturalist.observability.metrics.Window;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The cache readings, from three instant queries (entries, age, failed builds over the window)
 * joined by the {@code cache} label.
 */
final class CacheReadings {

    /** Micrometer's Prometheus names for the cache meters: dots to underscores, a counter gains {@code _total}. */
    static final String ENTRIES_METRIC = "naturalist_cache_entries";
    static final String AGE_METRIC = "naturalist_cache_age";
    static final String BUILDS_METRIC = "naturalist_cache_builds_total";

    private static final Observer observer = Observer.forClass(CacheReadings.class);

    private CacheReadings() {
    }

    /** The failed builds of each cache over the window. */
    private static String failedBuilds(Window window) {
        return "sum by (cache) (increase(%s{outcome=\"failed\"}[%ds]))"
                .formatted(BUILDS_METRIC, window.length().toSeconds());
    }

    /** Every cache's reading, asked through {@code instant}, or unanswered when any of its queries was. */
    static MetricsAnswer<CacheReading> read(Function<String, MetricsAnswer<MetricSample>> instant, Window window) {
        MethodObserver methodObserver = observer.forMethod("read");
        if (methodObserver.arguments(i -> i.notNull(instant, "instant").notNull(window, "window"))
                .observe(Level.WARN).isNotValid()) {
            return MetricsAnswer.unanswered();
        }
        // Arrays.asList keeps a null answer, so the WARN check below counts it instead of an NPE here.
        List<MetricsAnswer<MetricSample>> answers = Arrays.asList(
                instant.apply(ENTRIES_METRIC), instant.apply(AGE_METRIC), instant.apply(failedBuilds(window)));
        boolean allAnswered = !methodObserver.state(s -> s.valueObjectCollection(answers, "answers"))
                .observe(Level.WARN).isNotValid()
                && answers.stream().allMatch(MetricsAnswer::isAnswered);
        if (!allAnswered) {
            return MetricsAnswer.unanswered();
        }
        Map<String, Double> ages = byCache(validRows(methodObserver, answers.get(1)));
        Map<String, Double> failed = byCache(validRows(methodObserver, answers.get(2)));
        // the readings are handed on as built: the page that shows them observes each one
        List<CacheReading> readings = validRows(methodObserver, answers.get(0)).stream()
                .filter(sample -> !"(none)".equals(sample.label(MeterNames.CACHE)))
                .map(sample -> reading(sample, ages, failed))
                .sorted(Comparator.comparing(CacheReading::cache))
                .toList();
        return MetricsAnswer.of(readings);
    }

    /** The answer's sample rows that are valid, each invalid one counted at WARN and left out. */
    private static List<MetricSample> validRows(MethodObserver methodObserver, MetricsAnswer<MetricSample> answer) {
        return answer.rows().stream()
                .filter(methodObserver.validState(Level.WARN, (s, x) -> s.valueObject(x, "sample")))
                .toList();
    }

    private static CacheReading reading(MetricSample entries, Map<String, Double> ages, Map<String, Double> failed) {
        String cache = entries.label(MeterNames.CACHE);
        String type = entries.label(MeterNames.CACHE_TYPE);
        boolean snapshot = MeterNames.SNAPSHOT.equals(type);
        return new CacheReading(cache, type, entries.value(),
                snapshot ? ages.get(cache) : null,
                snapshot ? failed.getOrDefault(cache, 0.0) : null);
    }

    private static Map<String, Double> byCache(List<MetricSample> samples) {
        Map<String, Double> byCache = new HashMap<>();
        for (MetricSample sample : samples) {
            byCache.putIfAbsent(sample.label(MeterNames.CACHE), sample.value());
        }
        return byCache;
    }
}
