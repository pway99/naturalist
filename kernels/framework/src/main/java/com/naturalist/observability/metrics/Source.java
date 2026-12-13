package com.naturalist.observability.metrics;

import com.naturalist.observability.MeterNames;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * What can be counted, in Micrometer's names: the meter, the tags it may be grouped and filtered
 * by, and the tags every question about it is fixed to. A metrics store maps these names to its
 * own spelling. Nothing outside this list is ever asked of a store.
 */
public enum Source {
    /** Violated observations: every argument, state and caught-failure observation (ADR-017). */
    OBSERVATIONS(MeterNames.CHECK, MeterType.COUNTER, Map.of(MeterNames.OUTCOME, MeterNames.VIOLATED),
        List.of(MeterNames.CLASS, MeterNames.METHOD, MeterNames.NAME, MeterNames.CONSTRAINT,
                MeterNames.KIND, MeterNames.LEVEL, MeterNames.EXCEPTION, MeterNames.HANDLING,
                MeterNames.EVENT, MeterNames.SQL_STATE),
        MeterNames.CLASS),
    /** Served requests, by page template and status: Spring's {@code http.server.requests} timer. */
    REQUESTS("http.server.requests", MeterType.TIMER, Map.of(),
            List.of("method", "uri", "status", "outcome", "exception"),
            "uri");

    /** How the meter counts: a store spells a counter's count and a timer's count differently. */
    public enum MeterType {
        COUNTER,
        TIMER
    }

    private final String meter;
    private final MeterType meterType;
    private final Map<String, String> fixedTags;
    private final List<String> tags;
    private final String defaultBy;

    Source(String meter, MeterType meterType, Map<String, String> fixedTags, List<String> tags, String defaultBy) {
        this.meter = meter;
        this.meterType = meterType;
        this.fixedTags = fixedTags;
        this.tags = tags;
        this.defaultBy = defaultBy;
    }

    /** The Micrometer meter name, e.g. {@code naturalist.invariant.check}. */
    public String meter() {
        return meter;
    }

    public MeterType meterType() {
        return meterType;
    }

    /** Tags every question about this source is fixed to, e.g. only violated observations. */
    public Map<String, String> fixedTags() {
        return fixedTags;
    }

    /** The tags a question may group or filter by. */
    public List<String> tags() {
        return tags;
    }

    public String defaultBy() {
        return defaultBy;
    }

    /** The name a URL uses: {@code observations} or {@code requests}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The other source, which a filter on a shared tag can be carried to. */
    public Source other() {
        return this == OBSERVATIONS ? REQUESTS : OBSERVATIONS;
    }

    public static Optional<Source> parse(String key) {
        for (Source source : values()) {
            if (source.key().equals(key)) {
                return Optional.of(source);
            }
        }
        return Optional.empty();
    }
}
