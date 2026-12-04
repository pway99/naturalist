package com.naturalist.observability.metrics;

import java.time.Duration;
import java.util.Optional;

/**
 * The time windows a metrics question covers. Each is split into {@link #BUCKETS} buckets for
 * the timeline, so a query never asks for more than that many points per series.
 */
public enum Window {

    H1(Duration.ofHours(1), "1h"),
    H6(Duration.ofHours(6), "6h"),
    H24(Duration.ofHours(24), "24h");

    public static final int BUCKETS = 24;

    private final Duration length;
    private final String key;

    Window(Duration length, String key) {
        this.length = length;
        this.key = key;
    }

    public Duration length() {
        return length;
    }

    /** The window as a URL spells it: {@code 1h}, {@code 6h}, {@code 24h}. */
    public String key() {
        return key;
    }

    /** One timeline bucket: the window over {@link #BUCKETS}. */
    public Duration step() {
        return length.dividedBy(BUCKETS);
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
