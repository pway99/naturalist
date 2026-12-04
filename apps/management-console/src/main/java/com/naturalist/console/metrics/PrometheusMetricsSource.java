package com.naturalist.console.metrics;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Resilient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * {@link MetricsSource} over Prometheus's HTTP API ({@code /api/v1/query},
 * {@code /api/v1/query_range}, {@code /api/v1/label/<name>/values}).
 *
 * <p>Every way a query can fail (no connection, a timeout, an HTTP error, a body that is not
 * Prometheus JSON, {@code "status": "error"}) is noticed as swallowed and answers
 * {@linkplain MetricsAnswer#unanswered() unanswered}: the page shows the section as not
 * answered and renders the rest. Samples that are not finite ({@code NaN}, {@code ±Inf}) are
 * dropped.
 *
 * <p>Each request runs under {@value #STRATEGY}: a circuit breaker around a timeout, no retry. A
 * page load makes about ten queries, so a hung Prometheus opens the breaker within the first
 * page and later queries answer unanswered at once instead of each waiting out the timeout.
 */
@Resilient(name = PrometheusMetricsSource.STRATEGY)
public class PrometheusMetricsSource implements MetricsSource {

    /** The resilience strategy the composition root must register. */
    public static final String STRATEGY = "metrics.query";

    private static final Observer observer = Observer.forClass(PrometheusMetricsSource.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final RestClient restClient;
    private final Resilience resilience;

    PrometheusMetricsSource(RestClient restClient, Resilience resilience) {
        this.restClient = restClient;
        this.resilience = resilience;
    }

    /** A source reading the Prometheus at {@code properties.url()}, with its timeout on connect and read. */
    public static PrometheusMetricsSource create(MetricsProperties properties, Resilience resilience) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.timeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.timeout());
        RestClient restClient = RestClient.builder()
                .baseUrl(properties.url().toString())
                .requestFactory(requestFactory)
                .build();
        return new PrometheusMetricsSource(restClient, resilience);
    }

    @Override
    public MetricsAnswer<MetricSample> instant(String promQl) {
        observer.arguments("instant", i -> i.notBlank(promQl, "promQl")).throwWhenInvalid();
        Optional<JsonNode> data = fetch("instant", () -> restClient.get()
                .uri(b -> b.path("/api/v1/query").queryParam("query", "{query}").build(promQl))
                .retrieve()
                .body(String.class));
        if (data.isEmpty()) {
            return MetricsAnswer.unanswered();
        }
        List<MetricSample> samples = new ArrayList<>();
        for (JsonNode result : data.get().path("result")) {
            parse(result.path("value")).ifPresent(point ->
                    samples.add(new MetricSample(labels(result), point.value())));
        }
        return MetricsAnswer.of(samples);
    }

    @Override
    public MetricsAnswer<MetricSeries> range(String promQl, Instant start, Instant end, Duration step) {
        observer.arguments("range", i -> i
                .notBlank(promQl, "promQl")
                .notNull(start, "start")
                .notNull(end, "end")
                .notNull(step, "step"))
                .throwWhenInvalid();
        Optional<JsonNode> data = fetch("range", () -> restClient.get()
                .uri(b -> b.path("/api/v1/query_range")
                        .queryParam("query", "{query}")
                        .queryParam("start", start.getEpochSecond())
                        .queryParam("end", end.getEpochSecond())
                        .queryParam("step", step.toSeconds() + "s")
                        .build(promQl))
                .retrieve()
                .body(String.class));
        if (data.isEmpty()) {
            return MetricsAnswer.unanswered();
        }
        List<MetricSeries> series = new ArrayList<>();
        for (JsonNode result : data.get().path("result")) {
            List<TimedValue> points = new ArrayList<>();
            for (JsonNode pair : result.path("values")) {
                parse(pair).ifPresent(points::add);
            }
            series.add(new MetricSeries(labels(result), points));
        }
        return MetricsAnswer.of(series);
    }

    @Override
    public MetricsAnswer<String> labelValues(String label) {
        observer.arguments("labelValues", i -> i.notBlank(label, "label")).throwWhenInvalid();
        Optional<JsonNode> data = fetch("labelValues", () -> restClient.get()
                .uri("/api/v1/label/{label}/values", label)
                .retrieve()
                .body(String.class));
        if (data.isEmpty()) {
            return MetricsAnswer.unanswered();
        }
        List<String> values = new ArrayList<>();
        for (JsonNode value : data.get()) {
            values.add(value.asText());
        }
        return MetricsAnswer.of(values);
    }

    /**
     * Runs one request and returns its {@code data}, or empty when Prometheus did not answer
     * it. The failure is noticed here, the one place that swallows it.
     */
    private Optional<JsonNode> fetch(String methodName, Request request) {
        String raw;
        try {
            raw = resilience.circuitBreaker(STRATEGY).execute(() ->
                    resilience.timeout(STRATEGY).execute(request::body));
        } catch (RuntimeException failure) {
            // RestClient's own failures, and the facade's timeout and open-breaker exceptions,
            // whose types belong to the vendor adapter.
            observer.noticeError(methodName, "prometheusQuery", failure, Handling.SWALLOWED);
            return Optional.empty();
        }
        try {
            JsonNode body = raw == null ? null : JSON.readTree(raw);
            if (body == null || !"success".equals(body.path("status").asText())) {
                observer.noticeError(methodName, "prometheusAnswer",
                        new IllegalStateException(errorOf(body)), Handling.SWALLOWED);
                return Optional.empty();
            }
            return Optional.of(body.path("data"));
        } catch (JsonProcessingException failure) {
            observer.noticeError(methodName, "prometheusJson", failure, Handling.SWALLOWED);
            return Optional.empty();
        }
    }

    private static String errorOf(JsonNode body) {
        if (body == null) {
            return "Prometheus answered with an empty body";
        }
        return body.path("errorType").asText("unknown") + ": " + body.path("error").asText("");
    }

    private static Map<String, String> labels(JsonNode result) {
        Map<String, String> labels = new LinkedHashMap<>();
        Iterator<Map.Entry<String, JsonNode>> fields = result.path("metric").fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (!"__name__".equals(field.getKey())) {
                labels.put(field.getKey(), field.getValue().asText());
            }
        }
        return labels;
    }

    /** A {@code [seconds, "value"]} pair, or empty when the value is not a finite number. */
    private static Optional<TimedValue> parse(JsonNode pair) {
        if (!pair.isArray() || pair.size() != 2) {
            return Optional.empty();
        }
        double value;
        try {
            value = Double.parseDouble(pair.get(1).asText());
        } catch (NumberFormatException notANumber) {
            observer.noticeError("parse", "sampleValue", notANumber, Handling.SWALLOWED);
            return Optional.empty();
        }
        if (!Double.isFinite(value)) {
            return Optional.empty();
        }
        double seconds = pair.get(0).asDouble();
        return Optional.of(new TimedValue(Instant.ofEpochMilli(Math.round(seconds * 1000)), value));
    }

    @FunctionalInterface
    private interface Request {
        String body();
    }
}
