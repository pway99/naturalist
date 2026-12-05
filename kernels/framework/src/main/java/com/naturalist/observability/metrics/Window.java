package com.naturalist.observability.metrics;

import java.time.Duration;
import java.util.Optional;

/**
 * The time windows a metrics question covers. Each is split into {@link #buckets()} buckets for
 * the timeline: at most {@link #MAX_BUCKETS}, so a query never asks for more than that many points
 * per series, and none shorter than {@link #MIN_STEP}, so every bucket spans at least two of
 * Prometheus's 30-second scrapes and can show a count.
 */
public enum Window {

    M5(Duration.ofMinutes(5), "5m"),
    M15(Duration.ofMinutes(15), "15m"),
    M30(Duration.ofMinutes(30), "30m"),
    H1(Duration.ofHours(1), "1h"),
    H6(Duration.ofHours(6), "6h"),
    H24(Duration.ofHours(24), "24h");

    /** The most buckets a timeline is split into. */
    public static final int MAX_BUCKETS = 24;

    /**
     * The shortest bucket: two scrapes at {@code deploy/prometheus/prometheus.yml}'s 30-second
     * interval, the fewest {@code increase} can count from.
     */
    public static final Duration MIN_STEP = Duration.ofMinutes(1);

    private final Duration length;
    private final String key;

    Window(Duration length, String key) {
        this.length = length;
        this.key = key;
    }

    public Duration length() {
        return length;
    }

    /** The window as a URL spells it: {@code 5m}, {@code 1h}, {@code 24h}. */
    public String key() {
        return key;
    }

    /**
     * How many buckets the timeline is split into: {@link #MAX_BUCKETS}, or fewer when that many
     * would be shorter than {@link #MIN_STEP} (5 for 5m, 15 for 15m).
     */
    public int buckets() {
        return (int) Math.min(MAX_BUCKETS, length.dividedBy(MIN_STEP));
    }

    /** One timeline bucket: the window over {@link #buckets()}. */
    public Duration step() {
        return length.dividedBy(buckets());
    }


    public static Optional<Window> parse(String key) {
        for (Window window : values()) {
            if (window.key.equals(key)) {
                return Optional.of(window);
            }
        }
        return Optional.empty();
    }
}
