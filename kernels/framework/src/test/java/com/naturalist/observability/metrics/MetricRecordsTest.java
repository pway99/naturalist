package com.naturalist.observability.metrics;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The metrics page degrades and never throws, so its records take what they are given and hold no null. */
class MetricRecordsTest {

    private static final TimedValue POINT = new TimedValue(Instant.EPOCH, 1.0);

    @Test
    void missingPartsAreHeldAsEmpty() {
        assertThat(new MetricSample(null, 1.0).labels()).isEmpty();
        assertThat(new MetricSeries(null, null).labels()).isEmpty();
        assertThat(new MetricSeries(null, null).values()).isEmpty();
        assertThat(MetricsAnswer.of(null).rows()).isEmpty();
    }

    @Test
    void aNullElementIsLeftOut_andTheOthersStay() {
        assertThat(new MetricSeries(Map.of(), Arrays.asList(POINT, null)).values()).containsExactly(POINT);
        assertThat(MetricsAnswer.of(Arrays.asList("a", null, "b")).rows()).containsExactly("a", "b");
    }

    @Test
    void labelsWithANull_areHeldAsNone_andTheValueStays() {
        Map<String, String> labels = new HashMap<>(Map.of("class", "A"));
        labels.put("name", null);

        MetricSample sample = new MetricSample(labels, 3.0);

        assertThat(sample.label("class")).isEqualTo("(none)");
        assertThat(sample.value()).isEqualTo(3.0);
        assertThat(new MetricSeries(Collections.singletonMap(null, "A"), List.of()).labels()).isEmpty();
    }
}
