package com.naturalist.console.metrics;

import com.naturalist.observability.metrics.CacheReading;
import com.naturalist.observability.metrics.MetricSample;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code /metrics} rendered over a scripted metrics source seeded with what the local
 * Prometheus held for the failing {@code /insects/orders/araneae} on 2026-12-03: the request
 * answered 500 with {@code BadSqlGrammarException}, and {@code ConsoleErrorController} caught
 * it from a mapper's {@code selectByNaturalistAndSubjects}.
 */
@SpringBootTest
class MetricsControllerWebMvcTest {

    private static final String SQL_FAILURE =
            "ConsoleErrorController.error.unhandled.$Proxy128.selectByNaturalistAndSubjects";

    @TestConfiguration
    static class ScriptedMetrics {
        @Bean
        @Primary
        FakeMetricsSource scriptedMetricsSource() {
            return new FakeMetricsSource();
        }
    }

    @Autowired
    WebApplicationContext context;

    @Autowired
    FakeMetricsSource metrics;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        metrics.up()
                .ranking("class", List.of(sample(Map.of("class", "ConsoleErrorController"), 3.11)))
                .series(List.of(sample(Map.of(
                        "class", "ConsoleErrorController",
                        "method", "error",
                        "name", SQL_FAILURE,
                        "kind", "caught",
                        "exception", "BadSqlGrammarException",
                        "handling", "swallowed"), 3.11)))
                .ranking("uri", List.of(
                        sample(Map.of("uri", "/insects/orders/{name}"), 3.11),
                        sample(Map.of("uri", "/insects/orders"), 3.11)))
                .tagValues("class", List.of("ConsoleErrorController"))
                .tagValues("uri", List.of("/insects/orders/{name}", "/insects/orders"))
                .tagValues("exception", List.of("BadSqlGrammarException", "none"));
    }

    @AfterEach
    void tearDown() {
        metrics.up().caches(List.of());
    }

    @Test
    void anonymousRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/metrics"))
                .andExpect(status().is3xxRedirection())
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl()).contains("/login"));
    }

    @Test
    void naturalistRendersObservationsByClass() throws Exception {
        String html = render("/metrics");

        assertThat(html.substring(html.indexOf("<svg class=\"metrics-ranked\"")))
                .contains("ConsoleErrorController");
        assertThat(html).contains("selectByNaturalistAndSubjects").contains("BadSqlGrammarException");
    }

    @Test
    void observationsSeriesLeavesOutClassAndMethodTheNameRepeats() throws Exception {
        String html = render("/metrics");

        assertThat(html).contains("<th class=\"tag-name\">").doesNotContain("<th class=\"tag-class\">")
                .doesNotContain("<th class=\"tag-method\">");
        assertThat(render("/metrics?source=requests")).contains("<th class=\"tag-method\">");
    }

    @Test
    void seriesCellForATagTheSampleLacksIsBlank() throws Exception {
        String html = render("/metrics");

        // The fixture's sample carries no constraint and no level.
        assertThat(html).contains("<td class=\"tag-constraint\"></td>").contains("<td class=\"tag-level\"></td>");
    }

    @Test
    void barLinkRoundTripsBraces() throws Exception {
        String html = render("/metrics?source=requests");

        Matcher bar = Pattern.compile("<a href=\"([^\"]*uri=%2Finsects%2Forders%2F%7Bname%7D[^\"]*)\"").matcher(html);
        assertThat(bar.find()).as("bar link for /insects/orders/{name}").isTrue();

        String filtered = render(bar.group(1).replace("&amp;", "&"));
        assertThat(filtered).contains("uri: /insects/orders/{name}");
    }

    @Test
    void exceptionCarriesToOtherSource() throws Exception {
        String html = render("/metrics?source=requests&exception=BadSqlGrammarException");

        assertThat(html).contains("source=observations&amp;window=24h&amp;by=class&amp;exception=BadSqlGrammarException")
                .contains("Show observations with exception BadSqlGrammarException");
    }

    @Test
    void unknownFilterShowsMessage() throws Exception {
        String html = render("/metrics?class=Gone");

        assertThat(html).contains("No class \"Gone\" in Prometheus");
    }

    @Test
    void prometheusDownRendersEverySectionUnanswered() throws Exception {
        metrics.down();

        String html = render("/metrics");

        assertThat(html.split("Prometheus did not answer", -1)).hasSize(6);
    }

    @Test
    void emptyWindowSaysNothing() throws Exception {
        String html = render("/metrics?source=observations&class=ConsoleErrorController&by=kind");

        assertThat(html).contains("Nothing in the last 24h");
    }

    @Test
    void metrics_showsCachesTable() throws Exception {
        metrics.caches(List.of(
                new CacheReading("tree-of-life", "snapshot", 32.0, 120.0, 0.0),
                new CacheReading("compound-depiction-svg", "keyed", 5.0, null, null)));

        String html = render("/metrics");

        String caches = html.substring(html.indexOf("<h2>Caches</h2>"));
        assertThat(caches).contains("<table").contains("tree-of-life").contains("compound-depiction-svg")
                .contains(">32<").contains(">5<").contains(">120<");
        assertThat(caches).doesNotContain("metrics-cache-failing");
    }

    @Test
    void metrics_cacheWithFailedBuilds_marked() throws Exception {
        metrics.caches(List.of(new CacheReading("tree-of-life", "snapshot", 32.0, 120.0, 2.0)));

        assertThat(render("/metrics")).contains("class=\"metrics-cache-failing\"");
    }

    @Test
    void metrics_snapshotNeverBuilt_marked() throws Exception {
        metrics.caches(List.of(new CacheReading("tree-of-life", "snapshot", 0.0, null, 0.0)));

        assertThat(render("/metrics")).contains("class=\"metrics-cache-failing\"");
    }

    @Test
    void metrics_noCaches_saysNoneReported() throws Exception {
        assertThat(render("/metrics")).contains("No caches reported");
    }

    @Test
    void metrics_cachesUnanswered_saysNotAnswered() throws Exception {
        metrics.down();

        String html = render("/metrics");

        assertThat(html.substring(html.indexOf("<h2>Caches</h2>"))).contains("Prometheus did not answer");
    }

    @Test
    void adminAlsoRenders() throws Exception {
        mockMvc.perform(get("/metrics").with(user("pat").roles("ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void navLinksMetricsForSignedIn() throws Exception {
        assertThat(render("/")).contains("href=\"/metrics\"");
    }

    @Test
    void navHidesMetricsFromAnonymous() throws Exception {
        String home = mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(home).doesNotContain("href=\"/metrics\"");
    }

    private String render(String url) throws Exception {
        return mockMvc.perform(get(URI.create(url)).with(user("naturalist").roles("NATURALIST")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private static MetricSample sample(Map<String, String> labels, double value) {
        return new MetricSample(labels, value);
    }
}
