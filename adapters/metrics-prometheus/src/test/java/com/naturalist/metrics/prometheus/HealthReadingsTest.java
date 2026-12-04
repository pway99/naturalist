package com.naturalist.metrics.prometheus;

import com.naturalist.observability.metrics.Gauge;
import com.naturalist.observability.metrics.MetricSample;
import com.naturalist.observability.metrics.MetricsAnswer;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class HealthReadingsTest {

    private static final double GIB = 1024.0 * 1024 * 1024;

    private final Map<String, MetricsAnswer<MetricSample>> answers = new HashMap<>();
    private final Function<String, MetricsAnswer<MetricSample>> instant =
            promQl -> answers.getOrDefault(promQl, MetricsAnswer.of(List.of()));

    @Test
    void readsHeapConnectionsAndEachDisk() {
        answers.put(HealthReadings.HEAP_USED, one(Map.of(), 256.0 * 1024 * 1024));
        answers.put(HealthReadings.HEAP_MAX, one(Map.of(), 2 * GIB));
        answers.put(HealthReadings.DB_ACTIVE, one(Map.of(), 3.0));
        answers.put(HealthReadings.DB_MAX, one(Map.of(), 10.0));
        answers.put(HealthReadings.DISK_USED, one(Map.of("path", "/data/images"), 5 * GIB));
        answers.put(HealthReadings.DISK_TOTAL, one(Map.of("path", "/data/images"), 20 * GIB));

        assertThat(HealthReadings.read(instant).rows()).containsExactly(
                new Gauge("JVM heap", 256.0 * 1024 * 1024, 2 * GIB, true),
                new Gauge("Database connections", 3.0, 10.0, false),
                new Gauge("Disk /data/images", 5 * GIB, 20 * GIB, true));
    }

    @Test
    void anyUnansweredQueryLeavesTheSectionUnanswered() {
        answers.put(HealthReadings.DB_MAX, MetricsAnswer.unanswered());

        assertThat(HealthReadings.read(instant).isAnswered()).isFalse();
    }

    @Test
    void aNullAnswerLeavesTheSectionUnanswered() {
        assertThat(HealthReadings.read(promQl -> null).isAnswered()).isFalse();
    }

    @Test
    void noQueryFunctionIsUnanswered() {
        assertThat(HealthReadings.read(null).isAnswered()).isFalse();
    }

    @Test
    void aMissingLimitReadsAsZero() {
        answers.put(HealthReadings.DB_ACTIVE, one(Map.of(), 3.0));

        assertThat(HealthReadings.read(instant).rows()).containsExactly(new Gauge("Database connections", 3.0, 0.0, false));
    }

    private static MetricsAnswer<MetricSample> one(Map<String, String> labels, double value) {
        return MetricsAnswer.of(List.of(new MetricSample(labels, value)));
    }
}
