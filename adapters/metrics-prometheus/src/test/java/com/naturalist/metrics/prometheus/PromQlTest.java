package com.naturalist.metrics.prometheus;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.metrics.MetricsQuery;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SequencedMap;

import static com.naturalist.observability.metrics.Source.CHECKS;
import static com.naturalist.observability.metrics.Source.REQUESTS;
import static com.naturalist.observability.metrics.Window.H1;
import static com.naturalist.observability.metrics.Window.H24;
import static com.naturalist.observability.metrics.Window.H6;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** PromQL built from kernel queries; also the first consumer of {@link MetricsQuery}'s validation. */
class PromQlTest {

    @Test
    void checksRankingDefault() {
        assertThat(PromQl.ranking(MetricsQuery.of(CHECKS, H1))).isEqualTo(
                "topk(20, sum by (class) (increase(naturalist_invariant_check_total{outcome=\"violated\"}[3600s]))) > 0");
    }

    @Test
    void requestsWithFilter() {
        MetricsQuery query = MetricsQuery.of(REQUESTS, H6).by("status").with("uri", "/insects/orders/{name}");

        assertThat(PromQl.ranking(query)).isEqualTo(
                "topk(20, sum by (status) (increase(http_server_requests_seconds_count{uri=\"/insects/orders/{name}\"}[21600s]))) > 0");
    }

    @Test
    void timelineUsesStep() {
        assertThat(PromQl.timeline(MetricsQuery.of(CHECKS, H24)))
                .startsWith("topk(5, sum by (class)").contains("[3600s]");
    }

    @Test
    void seriesGroupsByEveryTag() {
        assertThat(PromQl.series(MetricsQuery.of(CHECKS, H1)))
                .startsWith("topk(100, sum by (class, method, name, constraint, kind, exception, handling, level)");
    }

    @Test
    void selectorWithoutFiltersKeepsTheFixedTags() {
        assertThat(PromQl.selector(CHECKS, Map.of()))
                .isEqualTo("naturalist_invariant_check_total{outcome=\"violated\"}");
        assertThat(PromQl.selector(REQUESTS, Map.of())).isEqualTo("http_server_requests_seconds_count{}");
    }

    @Test
    void escapesQuotesAndBackslashes() {
        assertThat(PromQl.selector(CHECKS, Map.of("name", "a\"b\\c\nd")))
                .isEqualTo("naturalist_invariant_check_total{outcome=\"violated\",name=\"a\\\"b\\\\c\\nd\"}");
    }

    @Test
    void filterValueIsEscapedInTheSelector() {
        assertThat(PromQl.ranking(MetricsQuery.of(CHECKS, H1).with("name", "x\"}) or vector(1) #")))
                .contains("name=\"x\\\"}) or vector(1) #\"");
    }

    @Test
    void unknownByThrows() {
        assertThatThrownBy(() -> MetricsQuery.of(CHECKS, H1).by("password"))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void unknownFilterKeyThrows() {
        SequencedMap<String, String> filters = new LinkedHashMap<>();
        filters.put("uri", "/x");

        assertThatThrownBy(() -> new MetricsQuery(CHECKS, "class", filters, H1))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void withAndWithoutKeepOrder() {
        MetricsQuery query = MetricsQuery.of(CHECKS, H1)
                .with("class", "A")
                .with("kind", "caught")
                .with("exception", "E")
                .without("class");

        assertThat(query.filters().sequencedKeySet()).containsExactly("kind", "exception");
    }

    @Test
    void windowStep() {
        assertThat(H6.step()).isEqualTo(Duration.ofMinutes(15));
        assertThat(PromQl.range(H1.step())).isEqualTo("150s");
    }
}
