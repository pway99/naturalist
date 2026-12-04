package com.naturalist.console.metrics;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * A stacked vertical bar chart's geometry: one column per time bucket, each column the
 * group-by tag's top values stacked bottom-up in legend order, the tallest column filling the
 * chart's height.
 *
 * <p>A range query evaluated every {@code step} from {@code start} gives each point the
 * count of the bucket that ends at its timestamp, so bucket {@code i} (covering
 * {@code [start + i·step, start + (i+1)·step)}) takes the point at {@code start + (i+1)·step}.
 * The point at {@code start} itself belongs to the bucket before the window and is dropped.
 *
 * @param columns     one per bucket, oldest first
 * @param legend      the group-by tag value of each series, in stacking order
 * @param columnWidth the width of one column's slot
 * @param width       the chart's width
 * @param height      the chart's height
 */
public record StackedTimeline(List<Column> columns, List<String> legend, int columnWidth, int width, int height) {

    private static final Observer observer = Observer.forClass(StackedTimeline.class);

    public StackedTimeline {
        columns = Copies.list(columns);
        legend = Copies.list(legend);
    }

    /**
     * One bucket.
     *
     * @param start    the bucket's start
     * @param x        the column's left edge
     * @param segments its non-empty series, bottom first
     */
    public record Column(Instant start, int x, List<Segment> segments) {

        public Column {
            segments = Copies.list(segments);
        }

        public long total() {
            return segments.stream().mapToLong(Segment::count).sum();
        }
    }

    /**
     * One series' part of a column.
     *
     * @param series the series' index in the legend (its colour)
     * @param y      the segment's top
     * @param height the segment's height
     * @param count  the bucket's count, rounded
     */
    public record Segment(int series, int y, int height, long count) {
    }

    public static StackedTimeline of(List<MetricSeries> given, String by, Instant start, Duration step,
                                     Integer buckets, Integer width, Integer height) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .notNull(given, "series")
                .notNull(by, "by")
                .notNull(start, "start")
                .notNull(step, "step")
                .isTrue(step, Duration::isPositive, "stepIsPositive")
                .greaterThan(buckets, 0, "buckets")
                .atLeast(width, buckets == null ? 1 : buckets, "width")
                .greaterThan(height, 0, "height"))
                .throwWhenInvalid();
        List<MetricSeries> series = given.stream()
                .filter(methodObserver.validArguments(Level.WARN, (a, s) -> a.valueObject(s, "series")))
                .toList();
        double[][] values = new double[series.size()][buckets];
        for (int s = 0; s < series.size(); s++) {
            for (TimedValue point : series.get(s).values()) {
                long bucket = Math.round((double) Duration.between(start, point.at()).toMillis() / step.toMillis()) - 1;
                if (bucket >= 0 && bucket < buckets) {
                    values[s][(int) bucket] = point.value();
                }
            }
        }
        double tallest = 0;
        for (int b = 0; b < buckets; b++) {
            double total = 0;
            for (double[] row : values) {
                total += row[b];
            }
            tallest = Math.max(tallest, total);
        }
        int columnWidth = width / buckets;
        List<Column> columns = new ArrayList<>();
        for (int b = 0; b < buckets; b++) {
            List<Segment> segments = new ArrayList<>();
            double below = 0;
            for (int s = 0; s < series.size(); s++) {
                double value = values[s][b];
                if (value <= 0) {
                    continue;
                }
                int bottom = height - scaled(below, tallest, height);
                int top = height - scaled(below + value, tallest, height);
                segments.add(new Segment(s, top, bottom - top, Math.round(value)));
                below += value;
            }
            columns.add(new Column(start.plus(step.multipliedBy(b)), b * columnWidth, segments));
        }
        List<String> legend = series.stream().map(s -> s.label(by)).toList();
        return new StackedTimeline(columns, legend, columnWidth, width, height);
    }

    private static int scaled(double value, double tallest, int height) {
        return tallest <= 0 ? 0 : (int) Math.round(value / tallest * height);
    }
}
