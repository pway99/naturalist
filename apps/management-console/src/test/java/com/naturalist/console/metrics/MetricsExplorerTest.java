package com.naturalist.console.metrics;

import com.naturalist.observability.metrics.MetricsCriteria;
import com.naturalist.observability.metrics.Source;
import com.naturalist.observability.metrics.Window;
import org.junit.jupiter.api.Test;

import java.time.Clock;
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
    void defaultsToObservationsByClassOneDay() {
        ExplorerView view = explorer.explore(Map.of(), true);

        assertThat(view.criteria().source()).isEqualTo(Source.OBSERVATIONS);
        assertThat(view.criteria().by()).isEqualTo("class");
        assertThat(view.criteria().window()).isEqualTo(Window.H24);
        assertThat(view.messages()).isEmpty();
        assertThat(metrics.rankingCalls()).containsExactly(view.criteria());
    }

    @Test
    void noParamsAtAllIsTheDefaultQuestion() {
        ExplorerView view = explorer.explore(null, true);

        assertThat(view.criteria()).isEqualTo(MetricsCriteria.of(Source.OBSERVATIONS, Window.H24));
        assertThat(view.messages()).isEmpty();
    }

    @Test
    void filtersFromParams() {
        metrics.tagValues("uri", List.of("/insects/orders/{name}", "/insects/orders"));

        ExplorerView view = explorer.explore(params(
                "source", "requests", "by", "status", "uri", "/insects/orders/{name}"), true);

        assertThat(view.criteria().by()).isEqualTo("status");
        assertThat(view.criteria().filters()).containsExactly(Map.entry("uri", "/insects/orders/{name}"));
    }

    @Test
    void unknownFilterValueIsAMessageNotAnError() {
        metrics.tagValues("class", List.of("ConsoleErrorController"));

        ExplorerView view = explorer.explore(params("class", "Gone"), true);

        assertThat(view.criteria().filters()).isEmpty();
        assertThat(view.messages()).containsExactly("No class \"Gone\" in Prometheus");
    }

    @Test
    void severityValueIsAcceptedWithoutAskingPrometheus() {
        ExplorerView view = explorer.explore(params("level", "warn"), true);

        assertThat(view.criteria().filters()).containsExactly(Map.entry("level", "warn"));
        assertThat(view.messages()).isEmpty();
    }

    @Test
    void requestOutcomeIsAcceptedWithoutAskingPrometheus() {
        ExplorerView view = explorer.explore(params("source", "requests", "outcome", "SERVER_ERROR"), true);

        assertThat(view.criteria().filters()).containsExactly(Map.entry("outcome", "SERVER_ERROR"));
    }

    @Test
    void severityOutsideTheVocabularyIsStillVerified() {
        metrics.tagValues("level", List.of("error"));

        ExplorerView view = explorer.explore(params("level", "fatal"), true);

        assertThat(view.criteria().filters()).isEmpty();
        assertThat(view.messages()).containsExactly("No level \"fatal\" in Prometheus");
    }

    @Test
    void signInContinueMarkerIsNotAFilter() {
        ExplorerView view = explorer.explore(params("continue", ""), true);

        assertThat(view.criteria().filters()).isEmpty();
        assertThat(view.messages()).isEmpty();
    }

    @Test
    void filterKeyNotATagIsDropped() {
        ExplorerView view = explorer.explore(params("source", "observations", "uri", "/x"), true);

        assertThat(view.criteria().filters()).isEmpty();
        assertThat(view.messages()).containsExactly("\"uri\" is not a tag of observations");
    }

    @Test
    void badWindowFallsBack() {
        ExplorerView view = explorer.explore(params("window", "7d"), true);

        assertThat(view.criteria().window()).isEqualTo(Window.H24);
        assertThat(view.messages()).containsExactly("Unknown window \"7d\"; showing 24h");
    }

    @Test
    void badByFallsBack() {
        ExplorerView view = explorer.explore(params("by", "uri"), true);

        assertThat(view.criteria().by()).isEqualTo("class");
        assertThat(view.messages()).containsExactly("\"uri\" is not a tag of observations; grouping by class");
    }

    @Test
    void prometheusDownKeepsFiltersAndReportsUnanswered() {
        metrics.down();

        ExplorerView view = explorer.explore(params("class", "X"), true);

        assertThat(view.criteria().filters()).containsExactly(Map.entry("class", "X"));
        assertThat(view.ranking().isAnswered()).isFalse();
        assertThat(view.timeline().isAnswered()).isFalse();
        assertThat(view.series().isAnswered()).isFalse();
        assertThat(view.messages()).isEmpty();
    }

    @Test
    void timelineEndsNow() {
        explorer.explore(params("window", "6h"), true);

        assertThat(metrics.timelineCalls()).singleElement().satisfies(call -> {
            assertThat(call.criteria().window()).isEqualTo(Window.H6);
            assertThat(call.end()).isEqualTo(NOW);
        });
    }

    @Test
    void forANonAdmin_requestsHideAdminPages() {
        ExplorerView view = explorer.explore(params("source", "requests"), false);

        assertThat(view.criteria().hidden()).containsExactly(Map.entry("uri", List.of("/admin/")));
        assertThat(metrics.rankingCalls()).containsExactly(view.criteria());
    }

    @Test
    void forANonAdmin_observationsHideAdminControllers() {
        ExplorerView view = explorer.explore(Map.of(), false);

        assertThat(view.criteria().hidden().get("class")).containsExactly(
                "AdminAccountsController", "AdminCatalogController", "AdminDomainServicesController",
                "AdminEolHierarchyController", "AdminEolPageBackfillController", "AdminResilienceController",
                "ArachnidRedescribeController",
                "InsectRedescribeController", "PhotoReviewController", "PlantRedescribeController",
                "ReferenceSitesController", "UsageController", "VertebrateRedescribeController");
    }

    @Test
    void forANonAdmin_aFilterNamingAnAdminPageFindsNothing() {
        metrics.tagValues("uri", List.of("/insects/orders", "/admin/accounts"));

        ExplorerView view = explorer.explore(params("source", "requests", "uri", "/admin/accounts"), false);

        assertThat(view.criteria().filters()).isEmpty();
        assertThat(view.messages()).containsExactly("No uri \"/admin/accounts\" in Prometheus");
    }

    @Test
    void forAnAdmin_nothingIsHidden() {
        metrics.tagValues("uri", List.of("/insects/orders", "/admin/accounts"));

        ExplorerView view = explorer.explore(params("source", "requests", "uri", "/admin/accounts"), true);

        assertThat(view.criteria().hidden()).isEmpty();
        assertThat(view.criteria().filters()).containsExactly(Map.entry("uri", "/admin/accounts"));
    }

    @Test
    void aMissingAdminFlagHidesAdminTraffic() {
        ExplorerView view = explorer.explore(params("source", "requests"), null);

        assertThat(view.criteria().hidden()).containsExactly(Map.entry("uri", List.of("/admin/")));
    }

    @Test
    void shortWindowsParse() {
        assertThat(explorer.explore(params("window", "5m"), true).criteria().window()).isEqualTo(Window.M5);
        assertThat(explorer.explore(params("window", "15m"), true).criteria().window()).isEqualTo(Window.M15);
        assertThat(explorer.explore(params("window", "30m"), true).criteria().window()).isEqualTo(Window.M30);
    }

    private static Map<String, String> params(String... keysAndValues) {
        Map<String, String> params = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            params.put(keysAndValues[i], keysAndValues[i + 1]);
        }
        return params;
    }
}
