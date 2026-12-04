package com.naturalist.console.metrics;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.MetricSample;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A horizontal bar chart's geometry: one bar per value of the group-by tag, largest first,
 * the largest spanning the chart beside a fixed label gutter.
 *
 * @param bars   the bars, largest first
 * @param width  the chart's width in SVG units
 * @param height the chart's height: one {@link #ROW} per bar, 0 with none
 */
public record RankedBars(List<Bar> bars, int width, int height) {

    /** Height of one bar's row. */
    public static final int ROW = 22;
    /** Width kept left of the bars for their labels. */
    public static final int LABEL_GUTTER = 320;

    private static final Observer observer = Observer.forClass(RankedBars.class);

    public RankedBars {
        bars = MetricViewCopies.list(bars);
    }

    /**
     * One bar.
     *
     * @param label  the tag value
     * @param count  the count, rounded for display ({@code increase} extrapolates fractions)
     * @param y      the row's top
     * @param length the bar's length, from the gutter
     */
    public record Bar(String label, long count, int y, int length) {
    }

    public static RankedBars of(List<MetricSample> samples, String by, Integer width) {
        MethodObserver methodObserver = observer.forMethod("of");
        boolean invalid = methodObserver.arguments(i -> i
                .notNull(samples, "samples")
                .notNull(by, "by")
                .greaterThan(width, LABEL_GUTTER, "width"))
                .observe(Level.WARN)
                .isNotValid();
        if (invalid) {
            return new RankedBars(List.of(), width == null ? 0 : width, 0);
        }
        List<MetricSample> sorted = samples.stream()
                .filter(methodObserver.validArguments(Level.WARN, (a, s) -> a.valueObject(s, "sample")))
                .sorted(Comparator.comparingDouble(MetricSample::value).reversed())
                .toList();
        double max = sorted.isEmpty() ? 0 : sorted.getFirst().value();
        int span = width - LABEL_GUTTER;
        List<Bar> bars = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            MetricSample sample = sorted.get(i);
            int length = max <= 0 ? 0 : (int) Math.round(sample.value() / max * span);
            bars.add(new Bar(sample.label(by), Math.round(sample.value()), i * ROW, length));
        }
        return new RankedBars(bars, width, bars.size() * ROW);
    }
}
