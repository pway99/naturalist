package com.naturalist.console.metrics;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

    private static final Observer observer = Observer.forClass(HealthGauges.class);

    private final MetricsSource metrics;

    HealthGauges(MetricsSource metrics) {
        this.metrics = Objects.requireNonNull(metrics, "metrics");
    }

    /** Every gauge, or unanswered when any of its queries was. */
    public MetricsAnswer<Gauge> read() {
        List<MetricsAnswer<MetricSample>> answers = List.of(
                metrics.instant(HEAP_USED), metrics.instant(HEAP_MAX),
                metrics.instant(DB_ACTIVE), metrics.instant(DB_MAX),
                metrics.instant(DISK_USED), metrics.instant(DISK_TOTAL));
        MethodObserver methodObserver = observer.forMethod("read");
        boolean allAnswered = !methodObserver.state(s -> s.valueObjectCollection(answers, "answers"))
                .observe(Level.WARN).isNotValid()
                && answers.stream().allMatch(MetricsAnswer::isAnswered);
        if (!allAnswered) {
            return MetricsAnswer.unanswered();
        }
        List<List<MetricSample>> rows = answers.stream()
                .map(a -> a.rows().stream()
                        .filter(methodObserver.validState(Level.WARN, (s, x) -> s.valueObject(x, "sample")))
                        .toList())
                .toList();
        List<Gauge> gauges = new ArrayList<>();
        single(rows.get(0), rows.get(1), "JVM heap", true, gauges);
        single(rows.get(2), rows.get(3), "Database connections", false, gauges);
        Map<String, Double> totals = rows.get(5).stream()
                .collect(Collectors.toMap(s -> s.label("path"), MetricSample::value, (a, b) -> a));
        for (MetricSample used : rows.get(4)) {
            String path = used.label("path");
            gauges.add(new Gauge("Disk " + path, used.value(), totals.getOrDefault(path, 0.0), true));
        }
        return MetricsAnswer.of(gauges);
    }

    private static void single(List<MetricSample> used, List<MetricSample> limit,
                               String label, boolean bytes, List<Gauge> gauges) {
        Function<List<MetricSample>, Double> first = rows -> rows.isEmpty() ? 0.0 : rows.getFirst().value();
        if (!used.isEmpty()) {
            gauges.add(new Gauge(label, first.apply(used), first.apply(limit), bytes));
        }
    }
}
