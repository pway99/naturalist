package com.naturalist.metrics.prometheus;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.CacheReading;
import com.naturalist.observability.metrics.Gauge;
import com.naturalist.observability.metrics.MetricSample;
import com.naturalist.observability.metrics.MetricSeries;
import com.naturalist.observability.metrics.MetricsAnswer;
import com.naturalist.observability.metrics.MetricsCriteria;
import com.naturalist.observability.metrics.MetricsSource;
import com.naturalist.observability.metrics.TimedValue;
import com.naturalist.observability.metrics.Window;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Resilient;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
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
 * {@code /api/v1/query_range}, {@code /api/v1/label/<name>/values}), on the JDK HTTP client.
 * {@link PromQl} turns each question into PromQL; this class sends it and reads the answer.
 * A question it cannot ask (invalid criteria, a missing argument) is observed at WARN and
 * answered unanswered: the metrics path degrades rather than throws.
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

    private final HttpClient http;
    private final String baseUrl;
    private final Duration timeout;
    private final Resilience resilience;

    PrometheusMetricsSource(HttpClient http, URI url, Duration timeout, Resilience resilience) {
        this.http = http;
        this.baseUrl = url.toString().replaceAll("/+$", "");
        this.timeout = timeout;
        this.resilience = resilience;
    }

    /** A source reading the Prometheus at {@code url}, with {@code timeout} on connect and on each request. */
    public static PrometheusMetricsSource create(URI url, Duration timeout, Resilience resilience) {
        observer.arguments("create", i -> i
                .notNull(url, "url")
                .notNull(timeout, "timeout")
                .notNull(resilience, "resilience"))
                .throwWhenInvalid();
        HttpClient http = HttpClient.newBuilder().connectTimeout(timeout).build();
        return new PrometheusMetricsSource(http, url, timeout, resilience);
    }

    @Override
    public MetricsAnswer<MetricSample> ranking(MetricsCriteria criteria) {
        if (observer.arguments("ranking", i -> i.criteria(criteria, "criteria")).observe(Level.WARN).isNotValid()) {
            return MetricsAnswer.unanswered();
        }
        return PromQl.ranking(criteria).map(this::instant).orElseGet(MetricsAnswer::unanswered);
    }

    @Override
    public MetricsAnswer<MetricSeries> timeline(MetricsCriteria criteria, Instant end) {
        if (observer.arguments("timeline", i -> i
                .criteria(criteria, "criteria")
                .notNull(end, "end"))
                .observe(Level.WARN)
                .isNotValid()) {
            return MetricsAnswer.unanswered();
        }
        Optional<String> promQl = PromQl.timeline(criteria);
        if (promQl.isEmpty()) {
            return MetricsAnswer.unanswered();
        }
        return range(promQl.get(), end.minus(criteria.window().length()), end, criteria.window().step());
    }

    @Override
    public MetricsAnswer<MetricSample> series(MetricsCriteria criteria) {
        if (observer.arguments("series", i -> i.criteria(criteria, "criteria")).observe(Level.WARN).isNotValid()) {
            return MetricsAnswer.unanswered();
        }
        return PromQl.series(criteria).map(this::instant).orElseGet(MetricsAnswer::unanswered);
    }

    @Override
    public MetricsAnswer<String> tagValues(MetricsCriteria criteria, String tag) {
        if (observer.arguments("tagValues", i -> i
                .criteria(criteria, "criteria")
                .notNull(tag, "tag"))
                .observe(Level.WARN)
                .isNotValid()) {
            return MetricsAnswer.unanswered();
        }
        return PromQl.tagValues(criteria, tag)
                .map(q -> labelValues(q.label(), q.match()))
                .orElseGet(MetricsAnswer::unanswered);
    }

    @Override
    public MetricsAnswer<Gauge> health() {
        return HealthReadings.read(this::instant);
    }

    @Override
    public MetricsAnswer<CacheReading> caches(Window window) {
        if (observer.arguments("caches", i -> i.notNull(window, "window")).observe(Level.WARN).isNotValid()) {
            return MetricsAnswer.unanswered();
        }
        return CacheReadings.read(this::instant, window);
    }

    MetricsAnswer<MetricSample> instant(String promQl) {
        MethodObserver methodObserver = observer.forMethod("instant");
        if (methodObserver.arguments(i -> i.notBlank(promQl, "promQl")).observe(Level.WARN).isNotValid()) {
            return MetricsAnswer.unanswered();
        }
        Optional<JsonNode> data = fetch(methodObserver, "/api/v1/query?query=" + encode(promQl));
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

    MetricsAnswer<MetricSeries> range(String promQl, Instant start, Instant end, Duration step) {
        MethodObserver methodObserver = observer.forMethod("range");
        boolean invalid = methodObserver.arguments(i -> i
                .notBlank(promQl, "promQl")
                .notNull(start, "start")
                .notNull(end, "end")
                .notNull(step, "step"))
                .observe(Level.WARN)
                .isNotValid();
        if (invalid) {
            return MetricsAnswer.unanswered();
        }
        Optional<JsonNode> data = fetch(methodObserver, "/api/v1/query_range?query=" + encode(promQl)
                + "&start=" + start.getEpochSecond()
                + "&end=" + end.getEpochSecond()
                + "&step=" + step.toSeconds() + "s");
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

    MetricsAnswer<String> labelValues(String label, String match) {
        MethodObserver methodObserver = observer.forMethod("labelValues");
        boolean invalid = methodObserver.arguments(i -> i
                .notBlank(label, "label")
                .notBlank(match, "match"))
                .observe(Level.WARN)
                .isNotValid();
        if (invalid) {
            return MetricsAnswer.unanswered();
        }
        Optional<JsonNode> data = fetch(methodObserver,
                "/api/v1/label/" + encode(label) + "/values?" + encode("match[]") + "=" + encode(match));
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
     * it: a failed request or an unreadable body is noticed, a non-2xx status or a reply that is
     * not {@code "success"} is observed at WARN. This is the one place that swallows them.
     */
    private Optional<JsonNode> fetch(MethodObserver methodObserver, String pathAndQuery) {
        HttpResponse<String> response;
        try {
            // Built inside the try: a url that is not http(s) fails here, and is answered unanswered.
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + pathAndQuery))
                    .timeout(timeout)
                    .GET()
                    .build();
            response = resilience.circuitBreaker(STRATEGY).execute(() ->
                    resilience.timeout(STRATEGY).execute(() -> send(methodObserver, request)));
        } catch (RuntimeException failure) {
            // A url that cannot be a request, the transport failure send wrapped, and the facade's
            // timeout and open-breaker exceptions, whose types belong to the vendor adapter.
            methodObserver.noticeError("prometheusQuery", failure, Handling.SWALLOWED);
            return Optional.empty();
        }
        boolean successStatus = response.statusCode() / 100 == 2;
        if (methodObserver.state(s -> s.isTrue(successStatus, "isSuccessStatus")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        JsonNode body;
        try {
            body = JSON.readTree(response.body());
        } catch (JsonProcessingException failure) {
            methodObserver.noticeError("jsonParse", failure, Handling.SWALLOWED);
            return Optional.empty();
        }
        boolean successReply = "success".equals(body.path("status").asText());
        if (methodObserver.state(s -> s.isTrue(successReply, "isSuccessReply")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of(body.path("data"));
    }

    private HttpResponse<String> send(MethodObserver methodObserver, HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException failure) {
            methodObserver.noticeError("httpSend", failure, Handling.WRAPPED);
            throw new UncheckedIOException(failure);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            methodObserver.noticeError("httpSend", failure, Handling.WRAPPED);
            throw new IllegalStateException("interrupted waiting for Prometheus", failure);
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

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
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
}
