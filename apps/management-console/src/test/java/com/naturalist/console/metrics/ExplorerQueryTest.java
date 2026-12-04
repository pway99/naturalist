package com.naturalist.console.metrics;

import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.SequencedMap;

import static com.naturalist.console.metrics.Source.CHECKS;
import static com.naturalist.console.metrics.Source.REQUESTS;
import static com.naturalist.console.metrics.Window.H1;
import static com.naturalist.console.metrics.Window.H24;
import static com.naturalist.console.metrics.Window.H6;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExplorerQueryTest {

    @Test
    void checksRankingDefault() {
        assertThat(ExplorerQuery.of(CHECKS, H1).ranking()).isEqualTo(
                "topk(20, sum by (class) (increase(naturalist_invariant_check_total{outcome=\"violated\"}[1h]))) > 0");
    }

    @Test
    void requestsWithFilter() {
        ExplorerQuery query = ExplorerQuery.of(REQUESTS, H6).by("status").with("uri", "/insects/orders/{name}");

        assertThat(query.ranking()).isEqualTo(
                "topk(20, sum by (status) (increase(http_server_requests_seconds_count{uri=\"/insects/orders/{name}\"}[6h]))) > 0");
    }

    @Test
    void timelineUsesStep() {
        String timeline = ExplorerQuery.of(CHECKS, H24).timeline();

        assertThat(timeline).startsWith("topk(5, sum by (class)").contains("[3600s]");
    }

    @Test
    void seriesGroupsByEveryTag() {
        assertThat(ExplorerQuery.of(CHECKS, H1).series())
                .startsWith("topk(100, sum by (class, method, name, constraint, kind, exception, handling, level)");
    }

    @Test
    void escapesQuotesAndBackslashes() {
        assertThat(ExplorerQuery.escape("a\"b\\c\nd")).isEqualTo("a\\\"b\\\\c\\nd");
    }

    @Test
    void filterValueIsEscapedInTheSelector() {
        assertThat(ExplorerQuery.of(CHECKS, H1).with("name", "x\"}) or vector(1) #").ranking())
                .contains("name=\"x\\\"}) or vector(1) #\"");
    }

    @Test
    void unknownByThrows() {
        assertThatThrownBy(() -> ExplorerQuery.of(CHECKS, H1).by("password"))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void unknownFilterKeyThrows() {
        SequencedMap<String, String> filters = new LinkedHashMap<>();
        filters.put("uri", "/x");

        assertThatThrownBy(() -> new ExplorerQuery(CHECKS, "class", filters, H1))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void withAndWithoutKeepOrder() {
        ExplorerQuery query = ExplorerQuery.of(CHECKS, H1)
                .with("class", "A")
                .with("kind", "caught")
                .with("exception", "E")
                .without("class");

        assertThat(query.filters().sequencedKeySet()).containsExactly("kind", "exception");
    }

    @Test
    void windowStep() {
        assertThat(H6.step()).isEqualTo(Duration.ofMinutes(15));
        assertThat(H1.stepPromQl()).isEqualTo("150s");
    }
}
