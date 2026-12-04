package com.naturalist.console.metrics;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.resilience.Resilience;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PrometheusMetricsSourceTest {

    private MockRestServiceServer server;
    private PrometheusMetricsSource source;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://prometheus.test");
        server = MockRestServiceServer.bindTo(builder).build();
        source = new PrometheusMetricsSource(builder.build(), Resilience.noOp());
    }

    @Test
    void instantParsesVector() {
        server.expect(requestTo(startsWith("http://prometheus.test/api/v1/query?")))
                .andExpect(queryParam("query", "up"))
                .andRespond(withSuccess("""
                        {"status":"success","data":{"resultType":"vector","result":[
                          {"metric":{"__name__":"x","class":"ConsoleErrorController","kind":"caught"},
                           "value":[1764763200.0,"3.11"]}]}}""", MediaType.APPLICATION_JSON));

        MetricsAnswer<MetricSample> answer = source.instant("up");

        assertThat(answer.isAnswered()).isTrue();
        assertThat(answer.rows()).containsExactly(new MetricSample(
                Map.of("class", "ConsoleErrorController", "kind", "caught"), 3.11));
        server.verify();
    }

    @Test
    void instantEncodesBracesAndQuotes() {
        server.expect(request -> assertThat(URLDecoder.decode(
                request.getURI().getRawQuery().substring("query=".length()), StandardCharsets.UTF_8))
                .isEqualTo("sum(x{uri=\"/insects/orders/{name}\"})"))
                .andRespond(withSuccess("{\"status\":\"success\",\"data\":{\"result\":[]}}",
                        MediaType.APPLICATION_JSON));

        MetricsAnswer<MetricSample> answer = source.instant("sum(x{uri=\"/insects/orders/{name}\"})");

        assertThat(answer.isAnswered()).isTrue();
        server.verify();
    }

    @Test
    void rangeParsesMatrix() {
        server.expect(requestTo(startsWith("http://prometheus.test/api/v1/query_range?")))
                .andExpect(queryParam("start", "1764741600"))
                .andExpect(queryParam("end", "1764763200"))
                .andExpect(queryParam("step", "900s"))
                .andRespond(withSuccess("""
                        {"status":"success","data":{"resultType":"matrix","result":[
                          {"metric":{"class":"A"},"values":[[1764741600,"1"],[1764742500,"2.5"]]}]}}""",
                        MediaType.APPLICATION_JSON));

        MetricsAnswer<MetricSeries> answer = source.range("up",
                Instant.ofEpochSecond(1764741600), Instant.ofEpochSecond(1764763200), Duration.ofMinutes(15));

        assertThat(answer.rows()).containsExactly(new MetricSeries(Map.of("class", "A"), List.of(
                new TimedValue(Instant.ofEpochSecond(1764741600), 1.0),
                new TimedValue(Instant.ofEpochSecond(1764742500), 2.5))));
    }

    @Test
    void labelValuesParsesList() {
        server.expect(requestTo("http://prometheus.test/api/v1/label/class/values"))
                .andRespond(withSuccess("{\"status\":\"success\",\"data\":[\"A\",\"B\"]}",
                        MediaType.APPLICATION_JSON));

        assertThat(source.labelValues("class").rows()).containsExactly("A", "B");
    }

    @Test
    void nanSamplesAreDropped() {
        server.expect(requestTo(startsWith("http://prometheus.test/api/v1/query?")))
                .andRespond(withSuccess("""
                        {"status":"success","data":{"result":[
                          {"metric":{"k":"a"},"value":[1,"NaN"]},
                          {"metric":{"k":"b"},"value":[1,"+Inf"]},
                          {"metric":{"k":"c"},"value":[1,"2"]}]}}""", MediaType.APPLICATION_JSON));

        assertThat(source.instant("up").rows()).containsExactly(new MetricSample(Map.of("k", "c"), 2.0));
    }

    @Test
    void errorStatusIsUnanswered() {
        server.expect(requestTo(startsWith("http://prometheus.test/api/v1/query?")))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"status\":\"error\",\"errorType\":\"bad_data\",\"error\":\"parse error\"}"));

        MetricsAnswer<MetricSample> answer = source.instant("up(");

        assertThat(answer.isAnswered()).isFalse();
        assertThat(answer.rows()).isEmpty();
    }

    @Test
    void errorStatusInA200IsUnanswered() {
        server.expect(requestTo(startsWith("http://prometheus.test/api/v1/query?")))
                .andRespond(withSuccess("{\"status\":\"error\",\"errorType\":\"timeout\",\"error\":\"x\"}",
                        MediaType.APPLICATION_JSON));

        assertThat(source.instant("up").isAnswered()).isFalse();
    }

    @Test
    void successWithoutAResultArrayIsUnanswered() {
        server.expect(requestTo(startsWith("http://prometheus.test/api/v1/query?")))
                .andRespond(withSuccess("{\"status\":\"success\",\"data\":{}}", MediaType.APPLICATION_JSON));

        assertThat(source.instant("up").isAnswered()).isFalse();
    }

    @Test
    void labelValuesThatAreNotAListAreUnanswered() {
        server.expect(requestTo("http://prometheus.test/api/v1/label/class/values"))
                .andRespond(withSuccess("{\"status\":\"success\",\"data\":{\"a\":\"A\"}}",
                        MediaType.APPLICATION_JSON));

        assertThat(source.labelValues("class").isAnswered()).isFalse();
    }

    @Test
    void serverErrorIsUnanswered() {
        server.expect(requestTo("http://prometheus.test/api/v1/label/class/values"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThat(source.labelValues("class").isAnswered()).isFalse();
    }

    @Test
    void malformedJsonIsUnanswered() {
        server.expect(requestTo(startsWith("http://prometheus.test/api/v1/query?")))
                .andRespond(withSuccess("not json", MediaType.TEXT_PLAIN));

        assertThat(source.instant("up").isAnswered()).isFalse();
    }

    @Test
    void connectionRefusedIsUnanswered() {
        PrometheusMetricsSource unreachable = new PrometheusMetricsSource(
                RestClient.builder().baseUrl("http://127.0.0.1:1").build(), Resilience.noOp());

        assertThat(unreachable.instant("up").isAnswered()).isFalse();
    }

    @Test
    void blankPromQlThrows() {
        assertThatThrownBy(() -> source.instant(" ")).isInstanceOf(InvariantViolationException.class);
    }
}
