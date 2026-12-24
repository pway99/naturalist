package com.naturalist.console.metrics;

import com.naturalist.observability.metrics.CacheReading;
import com.naturalist.observability.metrics.Gauge;
import com.naturalist.observability.metrics.MetricSample;
import com.naturalist.observability.metrics.MetricSeries;
import com.naturalist.observability.metrics.MetricsAnswer;
import com.naturalist.observability.metrics.MetricsCriteria;
import com.naturalist.observability.metrics.MetricsSource;
import com.naturalist.observability.metrics.Window;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A {@link MetricsSource} that answers from what a test gave it: rankings and timelines by the
 * group-by tag, one list of series, tag values by tag, the health gauges and the cache readings. Anything not
 * registered answers empty. Tag values leave out the criteria's hidden prefixes, as a store does. {@link #down()} makes every question unanswered.
 */
public class FakeMetricsSource implements MetricsSource {

    public record TimelineCall(MetricsCriteria criteria, Instant end) {
    }

    private final Map<String, List<MetricSample>> rankings = new HashMap<>();
    private final Map<String, List<MetricSeries>> timelines = new HashMap<>();
    private final Map<String, List<String>> tagValues = new HashMap<>();
    private final List<MetricsCriteria> rankingCalls = new ArrayList<>();
    private final List<TimelineCall> timelineCalls = new ArrayList<>();
    private List<MetricSample> series = List.of();
    private List<Gauge> gauges = List.of();
    private List<CacheReading> cacheReadings = List.of();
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

    public FakeMetricsSource caches(List<CacheReading> readings) {
        cacheReadings = readings;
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

    public List<MetricsCriteria> rankingCalls() {
        return rankingCalls;
    }

    public List<TimelineCall> timelineCalls() {
        return timelineCalls;
    }

    @Override
    public MetricsAnswer<MetricSample> ranking(MetricsCriteria criteria) {
        rankingCalls.add(criteria);
        return answer(rankings.getOrDefault(criteria.by(), List.of()));
    }

    @Override
    public MetricsAnswer<MetricSeries> timeline(MetricsCriteria criteria, Instant end) {
        timelineCalls.add(new TimelineCall(criteria, end));
        return answer(timelines.getOrDefault(criteria.by(), List.of()));
    }

    @Override
    public MetricsAnswer<MetricSample> series(MetricsCriteria criteria) {
        return answer(series);
    }

    @Override
    public MetricsAnswer<String> tagValues(MetricsCriteria criteria, String tag) {
        List<String> hidden = criteria.hidden().getOrDefault(tag, List.of());
        return answer(tagValues.getOrDefault(tag, List.of()).stream()
                .filter(value -> hidden.stream().noneMatch(value::startsWith))
                .toList());
    }

    @Override
    public MetricsAnswer<Gauge> health() {
        return answer(gauges);
    }

    @Override
    public MetricsAnswer<CacheReading> caches(Window window) {
        return answer(cacheReadings);
    }

    private <T> MetricsAnswer<T> answer(List<T> rows) {
        return down ? MetricsAnswer.unanswered() : MetricsAnswer.of(rows);
    }
}
