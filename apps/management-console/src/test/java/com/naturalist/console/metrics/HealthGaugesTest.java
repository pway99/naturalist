package com.naturalist.console.metrics;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

class HealthGaugesTest {

    private static final double GIB = 1024.0 * 1024 * 1024;

    private final FakeMetricsSource metrics = new FakeMetricsSource();
    private final HealthGauges health = new HealthGauges(metrics);

    @Test
    void readsHeapConnectionsAndEachDisk() {
        metrics.instant(HealthGauges.HEAP_USED, List.of(new MetricSample(Map.of(), 256.0 * 1024 * 1024)))
                .instant(HealthGauges.HEAP_MAX, List.of(new MetricSample(Map.of(), 2 * GIB)))
                .instant(HealthGauges.DB_ACTIVE, List.of(new MetricSample(Map.of(), 3.0)))
                .instant(HealthGauges.DB_MAX, List.of(new MetricSample(Map.of(), 10.0)))
                .instant(HealthGauges.DISK_USED, List.of(new MetricSample(Map.of("path", "/data/images"), 5 * GIB)))
                .instant(HealthGauges.DISK_TOTAL, List.of(new MetricSample(Map.of("path", "/data/images"), 20 * GIB)));

        MetricsAnswer<Gauge> gauges = health.read();

        assertThat(gauges.rows()).extracting(Gauge::label, Gauge::display, Gauge::percent).containsExactly(
                tuple("JVM heap", "256 MiB of 2.0 GiB", 13),
                tuple("Database connections", "3 of 10", 30),
                tuple("Disk /data/images", "5.0 GiB of 20.0 GiB", 25));
    }

    @Test
    void anyUnansweredQueryLeavesTheSectionUnanswered() {
        metrics.down();

        assertThat(health.read().isAnswered()).isFalse();
    }

    @Test
    void unknownLimitIsZeroPercent() {
        assertThat(new Gauge("x", 5, 0, false).percent()).isZero();
    }
}
