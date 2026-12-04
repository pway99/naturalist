package com.naturalist.console.metrics;

import com.naturalist.observability.metrics.Gauge;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GaugeBarTest {

    private static final double MIB = 1024.0 * 1024;

    @Test
    void bytesShowInMibThenGib() {
        assertThat(GaugeBar.of(new Gauge("JVM heap", 256 * MIB, 2048 * MIB, true)))
                .hasValue(new GaugeBar("JVM heap", 13, "256 MiB of 2.0 GiB"));
    }

    @Test
    void countsShowRounded() {
        assertThat(GaugeBar.of(new Gauge("Database connections", 3.0, 10.0, false)))
                .hasValue(new GaugeBar("Database connections", 30, "3 of 10"));
    }

    @Test
    void unknownLimitIsZeroPercent() {
        assertThat(GaugeBar.of(new Gauge("x", 5.0, 0.0, false)).orElseThrow().percent()).isZero();
    }

    @Test
    void fullerThanTheLimitStopsAtAHundred() {
        assertThat(GaugeBar.of(new Gauge("x", 12.0, 10.0, false)).orElseThrow().percent()).isEqualTo(100);
    }

    @Test
    void aGaugeItCannotDrawIsLeftOut() {
        assertThat(GaugeBar.of(null)).isEmpty();
        assertThat(GaugeBar.of(new Gauge("x", -1.0, 10.0, false))).isEmpty();
        assertThat(GaugeBar.of(new Gauge("x", Double.NaN, 10.0, false))).isEmpty();
    }
}
