package com.naturalist.console.metrics;

import com.naturalist.observability.metrics.Gauge;
import com.naturalist.observability.metrics.MetricSample;
import com.naturalist.observability.metrics.MetricSeries;
import com.naturalist.observability.metrics.MetricsAnswer;
import com.naturalist.observability.metrics.MetricsQuery;
import com.naturalist.observability.metrics.MetricsSource;
import com.naturalist.observability.metrics.Source;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A {@link MetricsSource} that answers from what a test gave it: rankings and timelines by the
 * group-by tag, one list of series, tag values by tag, and the health gauges. Anything not
 * registered answers empty. {@link #down()} makes every question unanswered.
 */
public class FakeMetricsSource implements MetricsSource {

    public record TimelineCall(MetricsQuery query, Instant end) {
    }

    private final Map<String, List<MetricSample>> rankings = new HashMap<>();
    private final Map<String, List<MetricSeries>> timelines = new HashMap<>();
    private final Map<String, List<String>> tagValues = new HashMap<>();
    private final List<MetricsQuery> rankingCalls = new ArrayList<>();
    private final List<TimelineCall> timelineCalls = new ArrayList<>();
    private List<MetricSample> series = List.of();
    private List<Gauge> gauges = List.of();
    private boolean down;

    public FakeMetricsSource ranking(String by, List<MetricSample> samples) {
        rankings.put(by, samples);
        return this;
    }

    public FakeMetricsSource timeline(String by, List<MetricSeries> answer) {
        timelines.put(by, answer);
        return this;
    }

    public FakeMetricsSource series(List<MetricSample> samples) {
        series = samples;
        return this;
    }

    public FakeMetricsSource tagValues(String tag, List<String> values) {
        tagValues.put(tag, values);
        return this;
    }

    public FakeMetricsSource health(List<Gauge> readings) {
        gauges = readings;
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

    public List<MetricsQuery> rankingCalls() {
        return rankingCalls;
    }

    public List<TimelineCall> timelineCalls() {
        return timelineCalls;
    }

    @Override
    public MetricsAnswer<MetricSample> ranking(MetricsQuery query) {
        rankingCalls.add(query);
        return answer(rankings.getOrDefault(query.by(), List.of()));
    }

    @Override
    public MetricsAnswer<MetricSeries> timeline(MetricsQuery query, Instant end) {
        timelineCalls.add(new TimelineCall(query, end));
        return answer(timelines.getOrDefault(query.by(), List.of()));
    }

    @Override
    public MetricsAnswer<MetricSample> series(MetricsQuery query) {
        return answer(series);
    }

    @Override
    public MetricsAnswer<String> tagValues(Source source, String tag) {
        return answer(tagValues.getOrDefault(tag, List.of()));
    }

    @Override
    public MetricsAnswer<Gauge> health() {
        return answer(gauges);
    }

    private <T> MetricsAnswer<T> answer(List<T> rows) {
        return down ? MetricsAnswer.unanswered() : MetricsAnswer.of(rows);
    }
}
