package com.naturalist.metrics.prometheus;

import com.naturalist.observability.metrics.MetricsCriteria;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.SequencedMap;

import static com.naturalist.observability.metrics.Source.OBSERVATIONS;
import static com.naturalist.observability.metrics.Source.REQUESTS;
import static com.naturalist.observability.metrics.Window.H1;
import static com.naturalist.observability.metrics.Window.H24;
import static com.naturalist.observability.metrics.Window.H6;
import static com.naturalist.observability.metrics.Window.M15;
import static com.naturalist.observability.metrics.Window.M30;
import static com.naturalist.observability.metrics.Window.M5;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * PromQL built from kernel queries. Also the first consumer of {@link MetricsCriteria}'s
 * {@code invariants()}: invalid criteria build nothing, it never throws.
 */
class PromQlTest {

    /**
     * A series first seen inside the range counts its first value too: {@code increase} alone needs an
     * earlier sample, so a first-ever failure would count nothing until it happened again.
     */
    @Test
    void observationsRankingDefault() {
        String s = "naturalist_invariant_check_total{outcome=\"violated\"}";
        String increase = "increase(" + s + "[3600s])";
        String born = "(min_over_time(" + s + "[3600s]) unless " + s + " offset 3600s)";
        assertThat(PromQl.ranking(MetricsCriteria.of(OBSERVATIONS, H1))).hasValue("topk(20, sum by (class) (("
                + increase + " + " + born + ") or " + increase + " or " + born + ")) > 0");
    }

    @Test
    void requestsWithFilter() {
        MetricsCriteria criteria = MetricsCriteria.of(REQUESTS, H6).by("status").with("uri", "/insects/orders/{name}");

        assertThat(PromQl.ranking(criteria).orElseThrow())
                .startsWith("topk(20, sum by (status) ((increase(http_server_requests_seconds_count{uri=\"/insects/orders/{name}\"}[21600s])")
                .endsWith(" offset 21600s))) > 0");
    }

    @Test
    void timelineUsesStep() {
        assertThat(PromQl.timeline(MetricsCriteria.of(OBSERVATIONS, H24)).orElseThrow())
                .startsWith("topk(5, sum by (class)").contains("[3600s]");
        assertThat(PromQl.timeline(MetricsCriteria.of(OBSERVATIONS, H1)).orElseThrow()).contains("[150s]").contains(" offset 150s)");
    }

    @Test
    void seriesGroupsByEveryTag() {
        assertThat(PromQl.series(MetricsCriteria.of(OBSERVATIONS, H1)).orElseThrow())
                .startsWith("topk(100, sum by (class, method, name, constraint, kind, level, exception, handling, event, sqlstate)");
    }

    @Test
    void tagValuesListsTheLabelOverTheSourcesFixedTags() {
        assertThat(PromQl.tagValues(MetricsCriteria.of(OBSERVATIONS, H1), "class")).hasValue(new PromQl.LabelCriteria(
                "class", "naturalist_invariant_check_total{outcome=\"violated\"}"));
        assertThat(PromQl.tagValues(MetricsCriteria.of(REQUESTS, H1), "uri")).hasValue(new PromQl.LabelCriteria(
                "uri", "http_server_requests_seconds_count{}"));
    }

    @Test
    void tagValuesForATagNotTheSourcesIsEmpty() {
        assertThat(PromQl.tagValues(MetricsCriteria.of(OBSERVATIONS, H1), "uri")).isEmpty();
        assertThat(PromQl.tagValues(null, "class")).isEmpty();
        assertThat(PromQl.tagValues(MetricsCriteria.of(null, H1), "class")).isEmpty();
        assertThat(PromQl.tagValues(MetricsCriteria.of(OBSERVATIONS, H1), null)).isEmpty();
    }

    @Test
    void hiddenPrefixesBecomeOneNegativeMatchPerTag() {
        MetricsCriteria criteria = MetricsCriteria.of(OBSERVATIONS, H1)
                .hiding("class", "AdminAccountsController")
                .hiding("class", "UsageController");

        assertThat(PromQl.ranking(criteria).orElseThrow()).contains(
                "naturalist_invariant_check_total{outcome=\"violated\",class!~\"(?:AdminAccountsController|UsageController).*\"}");
    }

    @Test
    void hiddenPrefixIsQuotedAsARegexLiteral() {
        MetricsCriteria criteria = MetricsCriteria.of(REQUESTS, H1).hiding("uri", "/admin.x(\"");

        assertThat(PromQl.series(criteria).orElseThrow())
                .contains("uri!~\"(?:/admin\\\\.x\\\\(\\\").*\"");
    }

    @Test
    void tagValuesLeavesOutHiddenSeries() {
        assertThat(PromQl.tagValues(MetricsCriteria.of(REQUESTS, H1).with("status", "500").hiding("uri", "/admin/"), "uri"))
                .hasValue(new PromQl.LabelCriteria("uri", "http_server_requests_seconds_count{uri!~\"(?:/admin/).*\"}"));
    }

    @Test
    void invalidHiddenBuildsNothing() {
        assertThat(PromQl.ranking(MetricsCriteria.of(OBSERVATIONS, H1).hiding("uri", "/admin/"))).isEmpty();
        assertThat(PromQl.ranking(MetricsCriteria.of(REQUESTS, H1).hiding("uri", ""))).isEmpty();
        assertThat(PromQl.ranking(MetricsCriteria.of(REQUESTS, H1).hiding("uri", null))).isEmpty();
        assertThat(PromQl.ranking(MetricsCriteria.of(REQUESTS, H1).hiding(null, "/admin/"))).isEmpty();
    }

    @Test
    void escapesQuotesAndBackslashes() {
        assertThat(PromQl.ranking(MetricsCriteria.of(OBSERVATIONS, H1).with("name", "a\"b\\c\nd")).orElseThrow())
                .contains("{outcome=\"violated\",name=\"a\\\"b\\\\c\\nd\"}");
    }

    @Test
    void filterValueIsEscapedInTheSelector() {
        assertThat(PromQl.ranking(MetricsCriteria.of(OBSERVATIONS, H1).with("name", "x\"}) or vector(1) #")).orElseThrow())
                .contains("name=\"x\\\"}) or vector(1) #\"");
    }

    @Test
    void unknownByBuildsNothing() {
        MetricsCriteria criteria = MetricsCriteria.of(OBSERVATIONS, H1).by("password");

        assertThat(PromQl.ranking(criteria)).isEmpty();
        assertThat(PromQl.timeline(criteria)).isEmpty();
        assertThat(PromQl.series(criteria)).isEmpty();
    }

    @Test
    void unknownFilterKeyBuildsNothing() {
        SequencedMap<String, String> filters = new LinkedHashMap<>();
        filters.put("uri", "/x");

        assertThat(PromQl.ranking(new MetricsCriteria(OBSERVATIONS, "class", filters, H1))).isEmpty();
    }

    @Test
    void nullPartsBuildNothing() {
        assertThat(PromQl.ranking(null)).isEmpty();
        assertThat(PromQl.ranking(MetricsCriteria.of(null, H1))).isEmpty();
        assertThat(PromQl.ranking(MetricsCriteria.of(OBSERVATIONS, null))).isEmpty();
        assertThat(PromQl.ranking(MetricsCriteria.of(OBSERVATIONS, H1).with("class", null))).isEmpty();
        assertThat(PromQl.ranking(MetricsCriteria.of(OBSERVATIONS, H1).with(null, "A"))).isEmpty();
    }

    @Test
    void nullFiltersAreHeldAsEmpty() {
        assertThat(new MetricsCriteria(OBSERVATIONS, "class", null, H1).filters()).isEmpty();
    }

    @Test
    void withAndWithoutKeepOrder() {
        MetricsCriteria criteria = MetricsCriteria.of(OBSERVATIONS, H1)
                .with("class", "A")
                .with("kind", "caught")
                .with("exception", "E")
                .without("class");

        assertThat(criteria.filters().sequencedKeySet()).containsExactly("kind", "exception");
    }

    @Test
    void windowStep() {
        assertThat(H6.step()).isEqualTo(Duration.ofMinutes(15));
    }

    /** Short windows keep every bucket at least a minute wide, two 30-second scrapes. */
    @Test
    void shortWindowsHaveFewerBucketsOfAtLeastAMinute() {
        assertThat(M5.buckets()).isEqualTo(5);
        assertThat(M5.step()).isEqualTo(Duration.ofMinutes(1));
        assertThat(M15.buckets()).isEqualTo(15);
        assertThat(M15.step()).isEqualTo(Duration.ofMinutes(1));
        assertThat(M30.buckets()).isEqualTo(24);
        assertThat(M30.step()).isEqualTo(Duration.ofSeconds(75));
        assertThat(H1.buckets()).isEqualTo(24);
        assertThat(H24.buckets()).isEqualTo(24);
    }

    @Test
    void shortWindowQueries() {
        assertThat(PromQl.ranking(MetricsCriteria.of(OBSERVATIONS, M5)).orElseThrow()).contains("[300s]");
        assertThat(PromQl.timeline(MetricsCriteria.of(OBSERVATIONS, M5)).orElseThrow())
                .contains("[60s]").contains(" offset 60s)");
    }
}
