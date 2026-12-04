package com.naturalist.metrics.prometheus;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.Gauge;
import com.naturalist.observability.metrics.MetricSample;
import com.naturalist.observability.metrics.MetricsAnswer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The health readings, from six instant queries: JVM heap, database connections and each watched
 * file system's space, each as used against its limit.
 */
final class HealthReadings {

    static final String HEAP_USED = "sum(jvm_memory_used_bytes{area=\"heap\"})";
    static final String HEAP_MAX = "sum(jvm_memory_max_bytes{area=\"heap\"} > 0)";
    static final String DB_ACTIVE = "sum(hikaricp_connections_active)";
    static final String DB_MAX = "sum(hikaricp_connections_max)";
    static final String DISK_USED = "sum by (path) (disk_total_bytes - disk_free_bytes)";
    static final String DISK_TOTAL = "sum by (path) (disk_total_bytes)";

    private static final Observer observer = Observer.forClass(HealthReadings.class);

    private HealthReadings() {
    }

    /** Every reading, asked through {@code instant}, or unanswered when any of its queries was. */
    static MetricsAnswer<Gauge> read(Function<String, MetricsAnswer<MetricSample>> instant) {
        MethodObserver methodObserver = observer.forMethod("read");
        if (methodObserver.arguments(i -> i.notNull(instant, "instant")).observe(Level.WARN).isNotValid()) {
            return MetricsAnswer.unanswered();
        }
        // Arrays.asList keeps a null answer, so the WARN check below counts it instead of an NPE here.
        List<MetricsAnswer<MetricSample>> answers = Arrays.asList(
                instant.apply(HEAP_USED), instant.apply(HEAP_MAX),
                instant.apply(DB_ACTIVE), instant.apply(DB_MAX),
                instant.apply(DISK_USED), instant.apply(DISK_TOTAL));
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
                               String label, Boolean bytes, List<Gauge> gauges) {
        Function<List<MetricSample>, Double> first = rows -> rows.isEmpty() ? 0.0 : rows.getFirst().value();
        if (!used.isEmpty()) {
            gauges.add(new Gauge(label, first.apply(used), first.apply(limit), bytes));
        }
    }
}
