package com.naturalist.metrics.prometheus;

import com.naturalist.observability.MeterNames;
import com.naturalist.observability.metrics.CacheReading;
import com.naturalist.observability.metrics.MetricSample;
import com.naturalist.observability.metrics.MetricsAnswer;
import com.naturalist.observability.metrics.Window;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class CacheReadingsTest {

    /** The failed-builds query over {@link Window#H1}, spelled out: an hour is 3600 seconds. */
    private static final String FAILED_BUILDS_H1 =
            "sum by (cache) (increase(naturalist_cache_builds_total{outcome=\"failed\"}[3600s]))";

    private final Map<String, MetricsAnswer<MetricSample>> answers = new HashMap<>();
    private final Function<String, MetricsAnswer<MetricSample>> instant =
            promQl -> answers.getOrDefault(promQl, MetricsAnswer.of(List.of()));

    @Test
    void joinsTheThreeQueriesByCacheAndSortsByName() {
        answers.put(CacheReadings.ENTRIES_METRIC, samples(typed("tree-of-life", "snapshot", 120.0), typed("depictions", "keyed", 7.0)));
        answers.put(CacheReadings.AGE_METRIC, samples(sample("tree-of-life", 42.5)));
        answers.put(FAILED_BUILDS_H1, samples(sample("tree-of-life", 2.0)));

        assertThat(CacheReadings.read(instant, Window.H1).rows()).containsExactly(
                new CacheReading("depictions", "keyed", 7.0, null, null),
                new CacheReading("tree-of-life", "snapshot", 120.0, 42.5, 2.0));
    }

    @Test
    void aSnapshotWithNoFailedBuildsInTheWindowReadsZero() {
        answers.put(CacheReadings.ENTRIES_METRIC, samples(typed("tree-of-life", "snapshot", 5.0)));
        answers.put(CacheReadings.AGE_METRIC, samples(sample("tree-of-life", 1.0)));

        assertThat(CacheReadings.read(instant, Window.H1).rows())
                .containsExactly(new CacheReading("tree-of-life", "snapshot", 5.0, 1.0, 0.0));
    }

    @Test
    void aSnapshotNotYetBuiltHasNoAge() {
        answers.put(CacheReadings.ENTRIES_METRIC, samples(typed("tree-of-life", "snapshot", 0.0)));

        assertThat(CacheReadings.read(instant, Window.H1).rows())
                .containsExactly(new CacheReading("tree-of-life", "snapshot", 0.0, null, 0.0));
    }

    @Test
    void nothingReportingIsAnsweredAndEmpty() {
        MetricsAnswer<CacheReading> answer = CacheReadings.read(instant, Window.H1);

        assertThat(answer.isAnswered()).isTrue();
        assertThat(answer.rows()).isEmpty();
    }

    @Test
    void anyUnansweredQueryLeavesItUnanswered() {
        answers.put(CacheReadings.AGE_METRIC, MetricsAnswer.unanswered());

        assertThat(CacheReadings.read(instant, Window.H1).isAnswered()).isFalse();
    }

    @Test
    void aNullAnswerOrNoArgumentsIsUnanswered() {
        assertThat(CacheReadings.read(promQl -> null, Window.H1).isAnswered()).isFalse();
        assertThat(CacheReadings.read(null, Window.H1).isAnswered()).isFalse();
        assertThat(CacheReadings.read(instant, null).isAnswered()).isFalse();
    }

    @Test
    void theQueriesNameWhatMicrometerExports() {
        PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        Gauge.builder(MeterNames.CACHE_ENTRIES, () -> 3.0).tag(MeterNames.CACHE, "c").tag(MeterNames.CACHE_TYPE, "snapshot").register(registry);
        Gauge.builder(MeterNames.CACHE_AGE, () -> 4.0).tag(MeterNames.CACHE, "c").tag(MeterNames.CACHE_TYPE, "snapshot").register(registry);
        Counter.builder(MeterNames.CACHE_BUILDS).tag(MeterNames.CACHE, "c").tag(MeterNames.OUTCOME, "failed").register(registry);

        String scrape = registry.scrape();

        assertThat(scrape).contains(CacheReadings.ENTRIES_METRIC + "{", CacheReadings.AGE_METRIC + "{", CacheReadings.BUILDS_METRIC + "{");
    }

    private static MetricsAnswer<MetricSample> samples(MetricSample... rows) {
        return MetricsAnswer.of(List.of(rows));
    }

    private static MetricSample sample(String cache, double value) {
        return new MetricSample(Map.of("cache", cache), value);
    }

    private static MetricSample typed(String cache, String type, double value) {
        return new MetricSample(Map.of("cache", cache, "type", type), value);
    }
}
