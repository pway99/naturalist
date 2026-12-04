package com.naturalist.console.metrics;

import java.time.Instant;
import java.util.List;

/**
 * What the metrics page shows for one {@link ExplorerQuery}: each section's answer, the
 * timeline's start, and any messages about request parameters that were not used.
 *
 * @param query    the question actually asked, after validation
 * @param ranking  counts per value of the group-by tag over the window
 * @param timeline counts per value of the group-by tag per bucket
 * @param series   every matching series with all its tags
 * @param start    the start of the window
 * @param messages why a request parameter was dropped or replaced, in request order
 */
public record ExplorerView(ExplorerQuery query,
                           MetricsAnswer<MetricSample> ranking,
                           MetricsAnswer<MetricSeries> timeline,
                           MetricsAnswer<MetricSample> series,
                           Instant start,
                           List<String> messages) {

    public ExplorerView {
        messages = List.copyOf(messages);
    }
}
