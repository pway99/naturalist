package com.naturalist.console.metrics;

import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.Gauge;

import java.util.Locale;

/**
 * One health {@link Gauge} as the page draws it: a bar filled to {@code percent} and its reading.
 *
 * @param label   what is measured, e.g. {@code JVM heap} or a disk path
 * @param percent how full, 0–100, rounded; 0 when the limit is unknown
 * @param display {@code 1.2 GiB of 4.0 GiB}, or {@code 3 of 10}
 */
public record GaugeBar(String label, int percent, String display) {

    private static final Observer observer = Observer.forClass(GaugeBar.class);

    /** The bar for a valid gauge. */
    static GaugeBar of(Gauge gauge) {
        observer.arguments("of", i -> i.valueObject(gauge, "gauge")).throwWhenInvalid();
        Double used = gauge.used();
        Double limit = gauge.limit();
        int percent = limit <= 0 ? 0 : (int) Math.round(Math.min(used / limit, 1) * 100);
        Boolean bytes = gauge.bytes();
        return new GaugeBar(gauge.label(), percent, format(used, bytes) + " of " + format(limit, bytes));
    }

    private static String format(Double value, Boolean bytes) {
        if (!bytes) {
            return String.valueOf(Math.round(value));
        }
        double mib = value / (1024 * 1024);
        if (mib < 1024) {
            return String.format(Locale.ROOT, "%.0f MiB", mib);
        }
        return String.format(Locale.ROOT, "%.1f GiB", mib / 1024);
    }
}
