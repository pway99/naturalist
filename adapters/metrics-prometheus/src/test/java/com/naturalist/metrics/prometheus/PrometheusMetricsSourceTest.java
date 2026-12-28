package com.naturalist.metrics.prometheus;

import com.naturalist.observability.metrics.MetricSample;
import com.naturalist.observability.metrics.MetricSeries;
import com.naturalist.observability.metrics.MetricsAnswer;
import com.naturalist.observability.metrics.MetricsCriteria;
import com.naturalist.observability.metrics.TimedValue;
import com.naturalist.observability.metrics.Window;
import com.naturalist.resilience.Resilience;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.naturalist.observability.metrics.Source.OBSERVATIONS;
import static org.assertj.core.api.Assertions.assertThat;

/** Real HTTP against a JDK stub server on an ephemeral port: no Prometheus, no network. */
class PrometheusMetricsSourceTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    private final List<URI> requests = new CopyOnWriteArrayList<>();
    private int status = 200;
    private String body = "{\"status\":\"success\",\"data\":{\"result\":[]}}";

    private HttpServer server;
    private PrometheusMetricsSource source;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requests.add(exchange.getRequestURI());
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        URI url = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/");
        source = PrometheusMetricsSource.create(url, TIMEOUT, Resilience.noOp());
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void instantParsesVector() {
        body = """
                {"status":"success","data":{"resultType":"vector","result":[
                  {"metric":{"__name__":"x","class":"ConsoleErrorController","kind":"caught"},
                   "value":[1764763200.0,"3.11"]}]}}""";

        MetricsAnswer<MetricSample> answer = source.instant("up");

        assertThat(answer.isAnswered()).isTrue();
        assertThat(answer.rows()).containsExactly(new MetricSample(
                Map.of("class", "ConsoleErrorController", "kind", "caught"), 3.11));
        assertThat(requests.getFirst().getPath()).isEqualTo("/api/v1/query");
        assertThat(query(requests.getFirst())).containsEntry("query", "up");
    }

    @Test
    void instantEncodesBracesAndQuotes() {
        String promQl = "sum(x{uri=\"/insects/orders/{name}\"} + 1)";

        assertThat(source.instant(promQl).isAnswered()).isTrue();
        assertThat(query(requests.getFirst())).containsEntry("query", promQl);
    }

    @Test
    void rangeParsesMatrix() {
        body = """
                {"status":"success","data":{"resultType":"matrix","result":[
                  {"metric":{"class":"A"},"values":[[1764741600,"1"],[1764742500,"2.5"]]}]}}""";

        MetricsAnswer<MetricSeries> answer = source.range("up",
                Instant.ofEpochSecond(1764741600), Instant.ofEpochSecond(1764763200), Duration.ofMinutes(15));

        assertThat(answer.rows()).containsExactly(new MetricSeries(Map.of("class", "A"), List.of(
                new TimedValue(Instant.ofEpochSecond(1764741600), 1.0),
                new TimedValue(Instant.ofEpochSecond(1764742500), 2.5))));
        assertThat(requests.getFirst().getPath()).isEqualTo("/api/v1/query_range");
        assertThat(query(requests.getFirst()))
                .containsEntry("start", "1764741600")
                .containsEntry("end", "1764763200")
                .containsEntry("step", "900s");
    }

    @Test
    void timelineAsksForTheWindowEndingAtEnd() {
        Instant end = Instant.ofEpochSecond(1764763200);

        source.timeline(MetricsCriteria.of(OBSERVATIONS, Window.H24), end);

        assertThat(query(requests.getFirst()))
                .containsEntry("start", String.valueOf(end.minus(Duration.ofHours(24)).getEpochSecond()))
                .containsEntry("end", "1764763200")
                .containsEntry("step", "3600s");
    }

    @Test
    void tagValuesParsesListAndMatchesTheSource() {
        body = "{\"status\":\"success\",\"data\":[\"A\",\"B\"]}";

        assertThat(source.tagValues(MetricsCriteria.of(OBSERVATIONS, Window.H1), "class").rows()).containsExactly("A", "B");
        assertThat(requests.getFirst().getPath()).isEqualTo("/api/v1/label/class/values");
        assertThat(query(requests.getFirst()))
                .containsEntry("match[]", "naturalist_invariant_check_total{outcome=\"violated\"}");
    }

    @Test
    void urlWithoutAnHttpSchemeIsUnanswered() {
        PrometheusMetricsSource noScheme = PrometheusMetricsSource.create(
                URI.create("localhost:" + server.getAddress().getPort() + "/"), TIMEOUT, Resilience.noOp());

        assertThat(noScheme.ranking(MetricsCriteria.of(OBSERVATIONS, Window.H1)).isAnswered()).isFalse();
        assertThat(requests).isEmpty();
    }

    @Test
    void tagThatIsNotTheSourcesIsUnansweredWithoutAsking() {
        assertThat(source.tagValues(MetricsCriteria.of(OBSERVATIONS, Window.H1), "uri").isAnswered()).isFalse();
        assertThat(requests).isEmpty();
    }

    @Test
    void nanSamplesAreDropped() {
        body = """
                {"status":"success","data":{"result":[
                  {"metric":{"k":"a"},"value":[1,"NaN"]},
                  {"metric":{"k":"b"},"value":[1,"+Inf"]},
                  {"metric":{"k":"c"},"value":[1,"2"]}]}}""";

        assertThat(source.instant("up").rows()).containsExactly(new MetricSample(Map.of("k", "c"), 2.0));
    }

    @Test
    void errorStatusIsUnanswered() {
        status = 400;
        body = "{\"status\":\"error\",\"errorType\":\"bad_data\",\"error\":\"parse error\"}";

        MetricsAnswer<MetricSample> answer = source.instant("up(");

        assertThat(answer.isAnswered()).isFalse();
        assertThat(answer.rows()).isEmpty();
    }

    @Test
    void errorStatusInA200IsUnanswered() {
        body = "{\"status\":\"error\",\"errorType\":\"timeout\",\"error\":\"x\"}";

        assertThat(source.instant("up").isAnswered()).isFalse();
    }

    @Test
    void successWithoutAResultArrayIsUnanswered() {
        body = "{\"status\":\"success\",\"data\":{}}";

        assertThat(source.instant("up").isAnswered()).isFalse();
    }

    @Test
    void labelValuesThatAreNotAListAreUnanswered() {
        body = "{\"status\":\"success\",\"data\":{\"a\":\"A\"}}";

        assertThat(source.tagValues(MetricsCriteria.of(OBSERVATIONS, Window.H1), "class").isAnswered()).isFalse();
    }

    @Test
    void serverErrorWithAnEmptyBodyIsUnanswered() {
        status = 503;
        body = "";

        assertThat(source.tagValues(MetricsCriteria.of(OBSERVATIONS, Window.H1), "class").isAnswered()).isFalse();
    }

    @Test
    void malformedJsonIsUnanswered() {
        body = "not json";

        assertThat(source.instant("up").isAnswered()).isFalse();
    }

    @Test
    void connectionRefusedIsUnanswered() {
        PrometheusMetricsSource unreachable =
                PrometheusMetricsSource.create(URI.create("http://127.0.0.1:1"), TIMEOUT, Resilience.noOp());

        assertThat(unreachable.instant("up").isAnswered()).isFalse();
    }

    @Test
    void blankPromQlIsUnansweredWithoutAsking() {
        assertThat(source.instant(" ").isAnswered()).isFalse();
        assertThat(requests).isEmpty();
    }

    @Test
    void invalidQueryIsUnansweredWithoutAsking() {
        MetricsCriteria criteria = MetricsCriteria.of(OBSERVATIONS, Window.H1).by("password");

        assertThat(source.ranking(criteria).isAnswered()).isFalse();
        assertThat(source.timeline(criteria, Instant.now()).isAnswered()).isFalse();
        assertThat(source.series(criteria).isAnswered()).isFalse();
        assertThat(source.ranking(null).isAnswered()).isFalse();
        assertThat(requests).isEmpty();
    }

    @Test
    void missingArgumentIsUnansweredWithoutAsking() {
        assertThat(source.series(null).isAnswered()).isFalse();
        assertThat(source.tagValues(null, "class").isAnswered()).isFalse();
        assertThat(source.tagValues(MetricsCriteria.of(OBSERVATIONS, Window.H1), null).isAnswered()).isFalse();
        assertThat(source.caches(null).isAnswered()).isFalse();
        assertThat(requests).isEmpty();
    }

    @Test
    void timelineWithoutAnEndIsUnansweredWithoutAsking() {
        assertThat(source.timeline(MetricsCriteria.of(OBSERVATIONS, Window.H1), null).isAnswered()).isFalse();
        assertThat(requests).isEmpty();
    }

    private static Map<String, String> query(URI uri) {
        Map<String, String> params = new HashMap<>();
        for (String pair : uri.getRawQuery().split("&")) {
            String[] parts = pair.split("=", 2);
            params.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                    URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
        }
        return params;
    }
}
