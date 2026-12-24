package com.naturalist.console.metrics;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.metrics.MetricSample;
import com.naturalist.observability.metrics.MetricSeries;
import com.naturalist.observability.metrics.MetricsAnswer;
import com.naturalist.observability.metrics.MetricsCriteria;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * What the metrics page shows for one {@link MetricsCriteria}: each section's answer, the
 * timeline's start, and any messages about request parameters that were not used.
 *
 * @param criteria the question actually asked, after validation
 * @param ranking  counts per value of the group-by tag over the window
 * @param timeline counts per value of the group-by tag per bucket
 * @param series   every matching series with all its tags
 * @param start    the start of the window
 * @param messages why a request parameter was dropped or replaced, in request order
 */
public record ExplorerView(MetricsCriteria criteria,
                           MetricsAnswer<MetricSample> ranking,
                           MetricsAnswer<MetricSeries> timeline,
                           MetricsAnswer<MetricSample> series,
                           Instant start,
                           List<String> messages) implements ReadModel {

    public ExplorerView {
        messages = MetricViewCopies.list(messages);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return (Constraints c) -> c
                .criteria(criteria, "criteria")
                .valueObject(ranking, "ranking")
                .valueObject(timeline, "timeline")
                .valueObject(series, "series")
                .notNull(start, "start")
                .notNull(messages, "messages");
    }
}
