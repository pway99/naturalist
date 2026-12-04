package com.naturalist.console.metrics;

import java.util.Locale;

/**
 * One health reading drawn as a bar against its limit.
 *
 * @param label what is measured, e.g. {@code JVM heap} or a disk path
 * @param used  how much is in use
 * @param limit the most there can be
 * @param bytes whether the values are bytes (shown in MiB/GiB) or plain counts
 */
public record Gauge(String label, double used, double limit, boolean bytes) {

    /** How full, 0–100, rounded. 0 when the limit is unknown. */
    public int percent() {
        if (limit <= 0) {
            return 0;
        }
        return (int) Math.round(Math.min(used / limit, 1) * 100);
    }

    /** {@code 1.2 GiB of 4.0 GiB}, or {@code 3 of 10}. */
    public String display() {
        return format(used) + " of " + format(limit);
    }

    private String format(double value) {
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
