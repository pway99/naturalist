package com.naturalist.observability.metrics;

import java.time.Instant;

/**
 * The metrics store, asked in the kernel's terms ({@link MetricsCriteria}, {@link Source}) and
 * answered as plain records. A store's adapter translates the question into its own query
 * language; no query text and no store type crosses this port.
 *
 * <p>A question the store does not answer (down, slow, refused, an answer of the wrong shape)
 * comes back {@linkplain MetricsAnswer#unanswered() unanswered}; it never throws for that.
 */
public interface MetricsSource {

    /**
     * The count per value of {@code criteria.by()} over the window, at most
     * {@value MetricsCriteria#RANKED}, leaving out values that counted nothing. One sample per value,
     * labelled with the {@code by} tag alone.
     */
    MetricsAnswer<MetricSample> ranking(MetricsCriteria criteria);

    /**
     * The count per value of {@code criteria.by()} in each of the window's {@link Window#buckets()}
     * buckets ending at {@code end}, for at most {@value MetricsCriteria#STACKED} values. Each point
     * is stamped with the end of the bucket it counts.
     */
    MetricsAnswer<MetricSeries> timeline(MetricsCriteria criteria, Instant end);

    /**
     * The count over the window of every matching series, labelled with all the source's tags, at
     * most {@value MetricsCriteria#SERIES}, leaving out series that counted nothing.
     */
    MetricsAnswer<MetricSample> series(MetricsCriteria criteria);

    /**
     * Every value the store holds for one of the criteria's source's tags, over its whole retention,
     * leaving out the criteria's hidden series. The criteria's filters, group-by and window play no part.
     */
    MetricsAnswer<String> tagValues(MetricsCriteria criteria, String tag);

    /** JVM heap, database connections and each watched file system's space, now. */
    MetricsAnswer<Gauge> health();

    /**
     * Each cache's entries, and a snapshot cache's age and builds that failed over the window,
     * sorted by name. Unanswered when the store is unreachable, never throws; an empty list when no
     * cache reports.
     */
    MetricsAnswer<CacheReading> caches(Window window);
}
