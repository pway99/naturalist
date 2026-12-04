package com.naturalist.console.metrics;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.MetricSeries;
import com.naturalist.observability.metrics.TimedValue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * A stacked vertical bar chart's geometry: one column per time bucket, each column the
 * group-by tag's top values stacked bottom-up in legend order, the tallest column filling the
 * chart's height. A series with nothing in the window is left out, and the rest are stacked
 * largest total first, so the biggest contributor sits at the bottom of every column.
 *
 * <p>A range query evaluated every {@code step} from {@code start} gives each point the
 * count of the bucket that ends at its timestamp, so bucket {@code i} (covering
 * {@code [start + i·step, start + (i+1)·step)}) takes the point at {@code start + (i+1)·step}.
 * The point at {@code start} itself belongs to the bucket before the window and is dropped.
 *
 * @param columns     one per bucket, oldest first
 * @param legend      the group-by tag value of each series, in stacking order
 * @param summaries   one per series, in stacking order: what the table under the chart shows
 * @param columnWidth the width of one column's slot
 * @param width       the chart's width
 * @param height      the chart's height
 */
public record StackedTimeline(List<Column> columns, List<String> legend, List<Summary> summaries,
                              int columnWidth, int width, int height) {

    private static final Observer observer = Observer.forClass(StackedTimeline.class);

    public StackedTimeline {
        columns = MetricViewCopies.list(columns);
        legend = MetricViewCopies.list(legend);
        summaries = MetricViewCopies.list(summaries);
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
            segments = MetricViewCopies.list(segments);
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

    /**
     * One series over the whole window.
     *
     * @param series     the series' index in the legend (its colour)
     * @param value      the group-by tag's value
     * @param total      the sum of its buckets, rounded
     * @param peak       its largest bucket, rounded
     * @param peakBucket the index of that bucket, the earliest when several tie
     * @param latest     its last bucket, rounded
     */
    public record Summary(int series, String value, long total, long peak, int peakBucket, long latest) {
    }

    public static StackedTimeline of(List<MetricSeries> given, String by, Instant start, Duration step,
                                     Integer buckets, Integer width, Integer height) {
        MethodObserver methodObserver = observer.forMethod("of");
        boolean invalid = methodObserver.arguments(i -> i
                .notNull(given, "series")
                .notNull(by, "by")
                .notNull(start, "start")
                .greaterThan(step, Duration.ZERO, "step")
                .greaterThan(buckets, 0, "buckets")
                .atLeast(width, buckets == null ? 1 : buckets, "width")
                .greaterThan(height, 0, "height"))
                .observe(Level.WARN)
                .isNotValid();
        if (invalid) {
            return new StackedTimeline(List.of(), List.of(), List.of(), 0,
                    width == null ? 0 : width, height == null ? 0 : height);
        }
        List<MetricSeries> series = given.stream()
                .filter(methodObserver.validArguments(Level.WARN, (a, s) -> a.valueObject(s, "series")))
                .toList();
        double[][] bucketed = new double[series.size()][buckets];
        for (int s = 0; s < series.size(); s++) {
            for (TimedValue point : series.get(s).values()) {
                long bucket = Math.round((double) Duration.between(start, point.at()).toMillis() / step.toMillis()) - 1;
                if (bucket >= 0 && bucket < buckets) {
                    bucketed[s][(int) bucket] = point.value();
                }
            }
        }
        List<Integer> shown = IntStream.range(0, series.size())
                .filter(s -> sum(bucketed[s]) > 0)
                .boxed()
                .sorted(Comparator.comparingDouble((Integer s) -> sum(bucketed[s])).reversed())
                .toList();
        double[][] values = shown.stream().map(s -> bucketed[s]).toArray(double[][]::new);
        List<String> legend = shown.stream().map(s -> series.get(s).label(by)).toList();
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
            for (int s = 0; s < values.length; s++) {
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
        List<Summary> summaries = new ArrayList<>();
        for (int s = 0; s < values.length; s++) {
            int peakBucket = 0;
            for (int b = 1; b < buckets; b++) {
                if (values[s][b] > values[s][peakBucket]) {
                    peakBucket = b;
                }
            }
            summaries.add(new Summary(s, legend.get(s), Math.round(sum(values[s])),
                    Math.round(values[s][peakBucket]), peakBucket, Math.round(values[s][buckets - 1])));
        }
        return new StackedTimeline(columns, legend, summaries, columnWidth, width, height);
    }

    private static double sum(double[] values) {
        return Arrays.stream(values).sum();
    }

    private static int scaled(Double value, Double tallest, Integer height) {
        return tallest <= 0 ? 0 : (int) Math.round(value / tallest * height);
    }
}
