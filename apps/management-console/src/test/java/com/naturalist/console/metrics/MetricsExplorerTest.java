package com.naturalist.console.metrics;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MetricsExplorerTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

    private final FakeMetricsSource metrics = new FakeMetricsSource();
    private final MetricsExplorer explorer = new MetricsExplorer(metrics, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void defaultsToChecksByClassOneDay() {
        ExplorerView view = explorer.explore(Map.of());

        assertThat(view.query().source()).isEqualTo(Source.CHECKS);
        assertThat(view.query().by()).isEqualTo("class");
        assertThat(view.query().window()).isEqualTo(Window.H24);
        assertThat(view.messages()).isEmpty();
        assertThat(metrics.instantCalls()).contains(
                "topk(20, sum by (class) (increase(naturalist_invariant_check_total{outcome=\"violated\"}[24h]))) > 0");
    }

    @Test
    void filtersFromParams() {
        metrics.labels("uri", List.of("/insects/orders/{name}", "/insects/orders"));

        ExplorerView view = explorer.explore(params(
                "source", "requests", "by", "status", "uri", "/insects/orders/{name}"));

        assertThat(view.query().by()).isEqualTo("status");
        assertThat(view.query().filters()).containsExactly(Map.entry("uri", "/insects/orders/{name}"));
    }

    @Test
    void unknownFilterValueIsAMessageNotAnError() {
        metrics.labels("class", List.of("ConsoleErrorController"));

        ExplorerView view = explorer.explore(params("class", "Gone"));

        assertThat(view.query().filters()).isEmpty();
        assertThat(view.messages()).containsExactly("No class \"Gone\" in Prometheus");
    }

    @Test
    void filterKeyNotATagIsDropped() {
        ExplorerView view = explorer.explore(params("source", "checks", "uri", "/x"));

        assertThat(view.query().filters()).isEmpty();
        assertThat(view.messages()).containsExactly("\"uri\" is not a tag of checks");
    }

    @Test
    void badWindowFallsBack() {
        ExplorerView view = explorer.explore(params("window", "7d"));

        assertThat(view.query().window()).isEqualTo(Window.H24);
        assertThat(view.messages()).containsExactly("Unknown window \"7d\"; showing 24h");
    }

    @Test
    void badByFallsBack() {
        ExplorerView view = explorer.explore(params("by", "uri"));

        assertThat(view.query().by()).isEqualTo("class");
        assertThat(view.messages()).containsExactly("\"uri\" is not a tag of checks; grouping by class");
    }

    @Test
    void prometheusDownKeepsFiltersAndReportsUnanswered() {
        metrics.down();

        ExplorerView view = explorer.explore(params("class", "X"));

        assertThat(view.query().filters()).containsExactly(Map.entry("class", "X"));
        assertThat(view.ranking().isAnswered()).isFalse();
        assertThat(view.timeline().isAnswered()).isFalse();
        assertThat(view.series().isAnswered()).isFalse();
        assertThat(view.messages()).isEmpty();
    }

    @Test
    void timelineRangeIsTheWindow() {
        explorer.explore(params("window", "6h"));

        assertThat(metrics.rangeCalls()).singleElement().satisfies(call -> {
            assertThat(call.start()).isEqualTo(Instant.parse("2026-12-03T06:00:00Z"));
            assertThat(call.end()).isEqualTo(NOW);
            assertThat(call.step()).isEqualTo(Duration.ofMinutes(15));
        });
    }

    private static Map<String, String> params(String... keysAndValues) {
        Map<String, String> params = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            params.put(keysAndValues[i], keysAndValues[i + 1]);
        }
        return params;
    }
}
