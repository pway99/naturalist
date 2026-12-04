package com.naturalist.console.metrics;

import java.time.Duration;
import java.time.Instant;

/**
 * The metrics store the console reads, as plain records. The one implementation reads
 * Prometheus over its HTTP API ({@link PrometheusMetricsSource}); nothing outside it sees a
 * Prometheus type or answer shape.
 *
 * <p>A query the store does not answer (down, slow, refused) comes back
 * {@linkplain MetricsAnswer#unanswered() unanswered}; it never throws for that.
 */
public interface MetricsSource {

    /** The value of each series matching {@code promQl}, evaluated now. */
    MetricsAnswer<MetricSample> instant(String promQl);

    /** Each series matching {@code promQl}, evaluated every {@code step} from start to end. */
    MetricsAnswer<MetricSeries> range(String promQl, Instant start, Instant end, Duration step);

    /** Every value the store holds for one label, over its whole retention. */
    MetricsAnswer<String> labelValues(String label);
}
