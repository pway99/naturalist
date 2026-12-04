package com.naturalist.console.metrics;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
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
import java.util.Objects;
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
        this.restClient = Objects.requireNonNull(restClient, "restClient");
        this.resilience = Objects.requireNonNull(resilience, "resilience");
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
        MethodObserver methodObserver = observer.forMethod("instant");
        methodObserver.arguments(i -> i.notBlank(promQl, "promQl")).throwWhenInvalid();
        Optional<JsonNode> data = fetch(methodObserver, () -> restClient.get()
                .uri(b -> b.path("/api/v1/query").queryParam("query", "{query}").build(promQl))
                .retrieve()
                .body(String.class));
        if (data.isEmpty() || isMisshapen(methodObserver, data.get().path("result"), "resultIsArray")) {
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
        MethodObserver methodObserver = observer.forMethod("range");
        methodObserver.arguments(i -> i
                .notBlank(promQl, "promQl")
                .notNull(start, "start")
                .notNull(end, "end")
                .notNull(step, "step"))
                .throwWhenInvalid();
        Optional<JsonNode> data = fetch(methodObserver, () -> restClient.get()
                .uri(b -> b.path("/api/v1/query_range")
                        .queryParam("query", "{query}")
                        .queryParam("start", start.getEpochSecond())
                        .queryParam("end", end.getEpochSecond())
                        .queryParam("step", step.toSeconds() + "s")
                        .build(promQl))
                .retrieve()
                .body(String.class));
        if (data.isEmpty() || isMisshapen(methodObserver, data.get().path("result"), "resultIsArray")) {
            return MetricsAnswer.unanswered();
        }
        List<MetricSeries> series = new ArrayList<>();
        for (JsonNode result : data.get().path("result")) {
            if (isMisshapen(methodObserver, result.path("values"), "valuesIsArray")) {
                continue;
            }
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
        MethodObserver methodObserver = observer.forMethod("labelValues");
        methodObserver.arguments(i -> i.notBlank(label, "label")).throwWhenInvalid();
        Optional<JsonNode> data = fetch(methodObserver, () -> restClient.get()
                .uri("/api/v1/label/{label}/values", label)
                .retrieve()
                .body(String.class));
        if (data.isEmpty() || isMisshapen(methodObserver, data.get(), "dataIsArray")) {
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
    private Optional<JsonNode> fetch(MethodObserver methodObserver, Request request) {
        String raw;
        try {
            raw = resilience.circuitBreaker(STRATEGY).execute(() ->
                    resilience.timeout(STRATEGY).execute(request::body));
        } catch (RuntimeException failure) {
            // RestClient's own failures, and the facade's timeout and open-breaker exceptions,
            // whose types belong to the vendor adapter.
            methodObserver.noticeError("prometheusQuery", failure, Handling.SWALLOWED);
            return Optional.empty();
        }
        try {
            JsonNode body = raw == null ? null : JSON.readTree(raw);
            if (body == null || !"success".equals(body.path("status").asText())) {
                methodObserver.noticeError("prometheusAnswer",
                        new IllegalStateException(errorOf(body)), Handling.SWALLOWED);
                return Optional.empty();
            }
            return Optional.of(body.path("data"));
        } catch (JsonProcessingException failure) {
            methodObserver.noticeError("jsonParse", failure, Handling.SWALLOWED);
            return Optional.empty();
        }
    }

    /**
     * Whether a part of a successful reply that must be an array is not one: Prometheus
     * answering in a shape we did not ask for, noticed at WARN so the page never shows a
     * misshapen reply as "nothing happened".
     */
    private static boolean isMisshapen(MethodObserver methodObserver, JsonNode node, String name) {
        boolean array = node.isArray();
        return methodObserver.state(s -> s.isTrue(array, name)).observe(Level.WARN).isNotValid();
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
        MethodObserver methodObserver = observer.forMethod("parse");
        boolean wellFormed = pair.isArray() && pair.size() == 2 && pair.get(0).isNumber();
        if (methodObserver.state(s -> s.isTrue(wellFormed, "isTimeValuePair")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        double value;
        try {
            value = Double.parseDouble(pair.get(1).asText());
        } catch (NumberFormatException notANumber) {
            methodObserver.noticeError("numberParse", notANumber, Handling.SWALLOWED);
            return Optional.empty();
        }
        // Prometheus answers NaN or ±Inf for some queries legitimately (0/0 in a ratio): a signal,
        // not a misbehaving reply, so INFO. The level is Pat's call (review 2026-12-03).
        boolean finite = Double.isFinite(value);
        if (methodObserver.state(s -> s.isTrue(finite, "isFiniteSample")).observe(Level.INFO).isNotValid()) {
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
