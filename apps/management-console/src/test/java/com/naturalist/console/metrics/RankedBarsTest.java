package com.naturalist.console.metrics;

import com.naturalist.observability.metrics.MetricSample;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RankedBarsTest {

    @Test
    void largestBarSpansTheChart() {
        RankedBars chart = RankedBars.of(List.of(sample("B", 1.5), sample("A", 3)), "class", 1000);

        assertThat(chart.bars()).extracting(RankedBars.Bar::label).containsExactly("A", "B");
        assertThat(chart.bars()).extracting(RankedBars.Bar::length).containsExactly(680, 340);
        assertThat(chart.bars()).extracting(RankedBars.Bar::y).containsExactly(0, 22);
        assertThat(chart.height()).isEqualTo(44);
    }

    @Test
    void fractionalCountsRound() {
        RankedBars chart = RankedBars.of(List.of(sample("A", 3.11), sample("B", 0.4)), "class", 1000);

        assertThat(chart.bars()).extracting(RankedBars.Bar::count).containsExactly(3L, 0L);
        assertThat(chart.bars().get(1).length()).isEqualTo(87);
    }

    @Test
    void argumentsItCannotDrawFromGiveAnEmptyChart() {
        assertThat(RankedBars.of(null, "class", 1000).bars()).isEmpty();
        assertThat(RankedBars.of(List.of(sample("A", 3)), null, 1000).bars()).isEmpty();
        assertThat(RankedBars.of(List.of(sample("A", 3)), "class", 10).bars()).isEmpty();
    }

    @Test
    void noBarsHasNoGeometry() {
        RankedBars chart = RankedBars.of(List.of(), "class", 1000);

        assertThat(chart.bars()).isEmpty();
        assertThat(chart.height()).isZero();
    }

    @Test
    void missingLabelIsNone() {
        RankedBars chart = RankedBars.of(List.of(new MetricSample(Map.of(), 1.0)), "class", 1000);

        assertThat(chart.bars().getFirst().label()).isEqualTo("(none)");
    }

    private static MetricSample sample(String value, double count) {
        return new MetricSample(Map.of("class", value), count);
    }
}
