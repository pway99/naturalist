package com.naturalist.console.metrics;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The error sources the metrics page explores, with the tags each may be grouped and filtered
 * by. Nothing outside this list reaches a query.
 */
public enum Source {

    /** Violated checks: every argument, state and caught-failure observation (ADR-017). */
    CHECKS("naturalist_invariant_check_total", "outcome=\"violated\"",
        List.of("class", "method", "name", "constraint", "kind", "exception", "handling", "level"),
        "class"),

    /** Served requests, by page template and status. */
    REQUESTS("http_server_requests_seconds_count", "",
            List.of("uri", "status", "method", "exception", "outcome"),
            "uri");

    private final String metric;
    private final String fixedSelector;
    private final List<String> tags;
    private final String defaultBy;

    Source(String metric, String fixedSelector, List<String> tags, String defaultBy) {
        this.metric = metric;
        this.fixedSelector = fixedSelector;
        this.tags = tags;
        this.defaultBy = defaultBy;
    }

    public String metric() {
        return metric;
    }

    public String fixedSelector() {
        return fixedSelector;
    }

    public List<String> tags() {
        return tags;
    }

    public String defaultBy() {
        return defaultBy;
    }

    /** The name the page's URL uses: {@code checks} or {@code requests}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The other source, which a filter on a shared tag can be carried to. */
    public Source other() {
        return this == CHECKS ? REQUESTS : CHECKS;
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
