package com.naturalist.console.metrics;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A {@link MetricsSource} that answers from what a test gave it: instant and range answers by
 * PromQL prefix (the first registered prefix that matches), label values by label. Anything
 * not registered answers empty. {@link #down()} makes every query unanswered.
 */
public class FakeMetricsSource implements MetricsSource {

    public record RangeCall(String promQl, Instant start, Instant end, Duration step) {
    }

    private final Map<String, List<MetricSample>> instants = new HashMap<>();
    private final Map<String, List<MetricSeries>> ranges = new HashMap<>();
    private final Map<String, List<String>> labels = new HashMap<>();
    private final List<String> instantCalls = new ArrayList<>();
    private final List<RangeCall> rangeCalls = new ArrayList<>();
    private boolean down;

    public FakeMetricsSource instant(String promQlPrefix, List<MetricSample> samples) {
        instants.put(promQlPrefix, samples);
        return this;
    }

    public FakeMetricsSource range(String promQlPrefix, List<MetricSeries> series) {
        ranges.put(promQlPrefix, series);
        return this;
    }

    public FakeMetricsSource labels(String label, List<String> values) {
        labels.put(label, values);
        return this;
    }

    public FakeMetricsSource down() {
        down = true;
        return this;
    }

    public FakeMetricsSource up() {
        down = false;
        return this;
    }

    public List<String> instantCalls() {
        return instantCalls;
    }

    public List<RangeCall> rangeCalls() {
        return rangeCalls;
    }

    @Override
    public MetricsAnswer<MetricSample> instant(String promQl) {
        instantCalls.add(promQl);
        if (down) {
            return MetricsAnswer.unanswered();
        }
        return MetricsAnswer.of(matching(instants, promQl));
    }

    @Override
    public MetricsAnswer<MetricSeries> range(String promQl, Instant start, Instant end, Duration step) {
        rangeCalls.add(new RangeCall(promQl, start, end, step));
        if (down) {
            return MetricsAnswer.unanswered();
        }
        return MetricsAnswer.of(matching(ranges, promQl));
    }

    @Override
    public MetricsAnswer<String> labelValues(String label) {
        if (down) {
            return MetricsAnswer.unanswered();
        }
        return MetricsAnswer.of(labels.getOrDefault(label, List.of()));
    }

    private static <T> List<T> matching(Map<String, List<T>> answers, String promQl) {
        return answers.entrySet().stream()
                .filter(e -> promQl.startsWith(e.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(List.of());
    }
}
