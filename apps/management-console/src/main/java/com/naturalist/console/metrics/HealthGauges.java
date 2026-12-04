package com.naturalist.console.metrics;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The metrics page's health section: JVM heap, database connections and each watched file
 * system's space, each as used against its limit, now.
 */
@Component
public class HealthGauges {

    static final String HEAP_USED = "sum(jvm_memory_used_bytes{area=\"heap\"})";
    static final String HEAP_MAX = "sum(jvm_memory_max_bytes{area=\"heap\"} > 0)";
    static final String DB_ACTIVE = "sum(hikaricp_connections_active)";
    static final String DB_MAX = "sum(hikaricp_connections_max)";
    static final String DISK_USED = "sum by (path) (disk_total_bytes - disk_free_bytes)";
    static final String DISK_TOTAL = "sum by (path) (disk_total_bytes)";

    private final MetricsSource metrics;

    HealthGauges(MetricsSource metrics) {
        this.metrics = metrics;
    }

    /** Every gauge, or unanswered when any of its queries was. */
    public MetricsAnswer<Gauge> read() {
        List<MetricsAnswer<MetricSample>> answers = List.of(
                metrics.instant(HEAP_USED), metrics.instant(HEAP_MAX),
                metrics.instant(DB_ACTIVE), metrics.instant(DB_MAX),
                metrics.instant(DISK_USED), metrics.instant(DISK_TOTAL));
        if (answers.stream().anyMatch(a -> !a.answered())) {
            return MetricsAnswer.unanswered();
        }
        List<Gauge> gauges = new ArrayList<>();
        single(answers.get(0), answers.get(1), "JVM heap", true, gauges);
        single(answers.get(2), answers.get(3), "Database connections", false, gauges);
        Map<String, Double> totals = answers.get(5).rows().stream()
                .collect(Collectors.toMap(s -> s.label("path"), MetricSample::value, (a, b) -> a));
        for (MetricSample used : answers.get(4).rows()) {
            String path = used.label("path");
            gauges.add(new Gauge("Disk " + path, used.value(), totals.getOrDefault(path, 0.0), true));
        }
        return MetricsAnswer.of(gauges);
    }

    private static void single(MetricsAnswer<MetricSample> used, MetricsAnswer<MetricSample> limit,
                               String label, boolean bytes, List<Gauge> gauges) {
        Function<MetricsAnswer<MetricSample>, Double> first =
                a -> a.rows().isEmpty() ? 0.0 : a.rows().getFirst().value();
        if (!used.rows().isEmpty()) {
            gauges.add(new Gauge(label, first.apply(used), first.apply(limit), bytes));
        }
    }
}
