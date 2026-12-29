package com.naturalist.observability.metrics;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

class MetricsCriteriaTest {

    private final MetricsCriteria criteria = MetricsCriteria.of(Source.REQUESTS, Window.H1);

    @Test
    void narrowsToATagValue_andBack() {
        MetricsCriteria narrowed = criteria.with("status", "500");

        assertThat(narrowed.filters()).containsExactly(entry("status", "500"));
        assertThat(narrowed.without("status")).isEqualTo(criteria);
    }

    /** Were the question answered as it was, a missing prefix would show the series the caller meant to hide. */
    @Test
    void withoutItsTagOrValue_noStoreAnswersTheQuestion() {
        assertThat(criteria.hiding("uri", null).source()).isNull();
        assertThat(criteria.hiding(null, "/admin/").source()).isNull();
        assertThat(criteria.with("status", null).source()).isNull();
        assertThat(criteria.with(null, "500").source()).isNull();
        assertThat(criteria.without(null).source()).isNull();
    }
}
