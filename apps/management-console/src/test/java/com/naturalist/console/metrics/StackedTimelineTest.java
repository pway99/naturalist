package com.naturalist.console.metrics;

import com.naturalist.observability.metrics.MetricSeries;
import com.naturalist.observability.metrics.TimedValue;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StackedTimelineTest {

    private static final Instant START = Instant.parse("2026-12-03T06:00:00Z");
    private static final Duration STEP = Duration.ofMinutes(15);

    @Test
    void argumentsItCannotDrawFromGiveAnEmptyChart() {
        assertThat(StackedTimeline.of(null, "class", START, STEP, 24, 960, 240).columns()).isEmpty();
        assertThat(StackedTimeline.of(List.of(), "class", null, STEP, 24, 960, 240).columns()).isEmpty();
        assertThat(StackedTimeline.of(List.of(), "class", START, Duration.ZERO, 24, 960, 240).columns()).isEmpty();
        assertThat(StackedTimeline.of(List.of(), "class", START, STEP, 0, 960, 240).columns()).isEmpty();
    }

    @Test
    void timelineStacksSeriesInLegendOrder() {
        StackedTimeline chart = StackedTimeline.of(List.of(
                series("A", point(4, 2)),
                series("B", point(4, 1))), "class", START, STEP, 24, 960, 240);

        StackedTimeline.Column column = chart.columns().get(3);
        assertThat(chart.legend()).containsExactly("A", "B");
        assertThat(column.start()).isEqualTo(START.plus(STEP.multipliedBy(3)));
        assertThat(column.x()).isEqualTo(120);
        assertThat(column.segments()).extracting(StackedTimeline.Segment::series).containsExactly(0, 1);
        assertThat(column.segments()).extracting(StackedTimeline.Segment::height).containsExactly(160, 80);
        assertThat(column.segments().get(0).y()).isEqualTo(80);
        assertThat(column.segments().get(1).y()).isEqualTo(0);
        assertThat(column.total()).isEqualTo(3);
    }

    @Test
    void missingPointsAreZero() {
        StackedTimeline chart = StackedTimeline.of(List.of(series("A", point(1, 5))),
                "class", START, STEP, 24, 960, 240);

        assertThat(chart.columns()).hasSize(24);
        assertThat(chart.columns().stream().filter(c -> c.segments().isEmpty())).hasSize(23);
        assertThat(chart.columns().getFirst().segments()).hasSize(1);
    }

    @Test
    void pointAtTheWindowStartIsDropped() {
        StackedTimeline chart = StackedTimeline.of(List.of(series("A", point(0, 9))),
                "class", START, STEP, 24, 960, 240);

        assertThat(chart.columns()).allSatisfy(c -> assertThat(c.segments()).isEmpty());
    }

    @Test
    void tallestColumnFillsHeight() {
        StackedTimeline chart = StackedTimeline.of(List.of(
                series("A", point(2, 1), point(5, 3)),
                series("B", point(5, 3))), "class", START, STEP, 24, 960, 240);

        int filled = chart.columns().get(4).segments().stream().mapToInt(StackedTimeline.Segment::height).sum();
        assertThat(filled).isEqualTo(240);
        assertThat(chart.columns().get(1).segments().getFirst().height()).isEqualTo(40);
    }

    @Test
    void seriesWithNothingInTheWindowIsLeftOut() {
        StackedTimeline chart = StackedTimeline.of(List.of(
                series("Quiet", point(3, 0)),
                series("Before", point(0, 7)),
                series("Busy", point(3, 2))), "class", START, STEP, 24, 960, 240);

        assertThat(chart.legend()).containsExactly("Busy");
        assertThat(chart.summaries()).extracting(StackedTimeline.Summary::value).containsExactly("Busy");
    }

    @Test
    void seriesAreStackedLargestTotalFirst() {
        StackedTimeline chart = StackedTimeline.of(List.of(
                series("Small", point(2, 1)),
                series("Large", point(2, 2), point(3, 3))), "class", START, STEP, 24, 960, 240);

        assertThat(chart.legend()).containsExactly("Large", "Small");
        assertThat(chart.columns().get(1).segments()).extracting(StackedTimeline.Segment::series)
                .containsExactly(0, 1);
    }

    @Test
    void summaryGivesTotalPeakAndLatest() {
        StackedTimeline chart = StackedTimeline.of(List.of(
                series("A", point(2, 1), point(5, 3), point(24, 2))), "class", START, STEP, 24, 960, 240);

        assertThat(chart.summaries()).containsExactly(new StackedTimeline.Summary(0, "A", 6, 3, 4, 2));
    }

    private static MetricSeries series(String value, TimedValue... points) {
        return new MetricSeries(Map.of("class", value), List.of(points));
    }

    /** The point that closes bucket {@code end - 1}. */
    private static TimedValue point(int end, double value) {
        return new TimedValue(START.plus(STEP.multipliedBy(end)), value);
    }
}
