package com.naturalist.observability;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Metrics;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import org.apache.commons.lang3.StringUtils;

/**
 * A named metric with typed tags, following Micrometer naming conventions:
 * lowercase, dot-separated metric names and tag keys. Tag values are preserved
 * verbatim — observation scopes and constraint names carry mixed case by design.
 *
 * <p>Invalid input is silently normalised rather than rejected — the observability
 * framework must never throw from metric emission.
 *
 * <p>Usage:
 * <pre>{@code
 * Metric.counter("naturalist.invariant.check")
 *       .tag("constraint", "NotBlankConstraint")
 *       .tag("class", "CompoundQuery")
 *       .tag("method", "getByName")
 *       .tag("outcome", "violated")
 *       .incrementCounter();
 * }</pre>
 */
public final class Metric {

    private final String name;
    private final List<Tag> tags;

    /**
     * A key-value tag pair. Keys are normalised to Micrometer convention
     * (lowercase, dot-separated). Values are preserved as-is.
     */
    public record Tag(String key, String value) {
        public Tag {
            key = normalizeName(key);
            value = value == null ? "none" : value;
        }
    }

    private Metric(String name) {
        this.name = normalizeName(name);
        this.tags = new ArrayList<>();
    }

    /**
     * Create a counter metric with the given name.
     */
    public static Metric counter(String name) {
        return new Metric(name);
    }

    /**
     * Create a gauge metric with the given name; {@link #registerGauge} is its terminal operation.
     */
    public static Metric gauge(String name) {
        return new Metric(name);
    }

    public String name() {
        return name;
    }

    public List<Tag> tags() {
        return List.copyOf(tags);
    }

    public Metric tag(String key, String value) {
        tags.add(new Tag(key, value));
        return this;
    }

    public Metric tag(String key, boolean value) {
        return tag(key, String.valueOf(value));
    }

    /**
     * Terminal operation — increments this counter on Micrometer's global
     * {@link Metrics#globalRegistry}. The global registry is a
     * {@code CompositeMeterRegistry} that delegates to all registered backends.
     * When no backends are configured it is effectively a no-op.
     */
    public void incrementCounter() {
        Metrics.counter(name, tagsAsArray()).increment();
    }

    /**
     * Terminal operation — registers this gauge on Micrometer's global {@link Metrics#globalRegistry}, read
     * from {@code value} at each scrape, which must not throw. Micrometer keeps one gauge per name and tags:
     * registering the same ones again is harmless and keeps the first supplier. The supplier is held
     * strongly, so the gauge outlives the caller's reference to it.
     */
    public void registerGauge(Supplier<Number> value) {
        Gauge.builder(name, value).tags(tagsAsArray()).strongReference(true).register(Metrics.globalRegistry);
    }

    /**
     * Terminal operation — registers this counter on Micrometer's global {@link Metrics#globalRegistry} without
     * incrementing it, so it reports zero until its first increment and a rate over it sees that first one.
     */
    public void registerCounter() {
        Metrics.counter(name, tagsAsArray());
    }

    /**
     * Terminal operation — registers this gauge on Micrometer's global {@link Metrics#globalRegistry}, read from
     * {@code value} applied to {@code state} at each scrape, which must not throw. A gauge already registered under
     * the same name and tags is removed first, so the newest state is the one reported. The state is held weakly:
     * the gauge does not keep it alive, and reports {@code NaN} once it is collected.
     */
    public <S> void replaceGauge(S state, ToDoubleFunction<S> value) {
        String[] tagArray = tagsAsArray();
        Gauge existing = Metrics.globalRegistry.find(name).tags(tagArray).gauge();
        if (existing != null) {
            Metrics.globalRegistry.remove(existing);
        }
        Gauge.builder(name, state, value).tags(tagArray).strongReference(false).register(Metrics.globalRegistry);
    }

    /**
     * Normalise a metric name or tag key to Micrometer convention: lowercase,
     * dot-separated, no leading/trailing dots, no consecutive dots. Spaces and
     * underscores become dots. Null or blank input becomes "unknown".
     */
    static String normalizeName(String input) {
        if (StringUtils.isBlank(input)) {
            return "unknown";
        }
        return input.strip()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[\\s_]+", ".")
                .replaceAll("\\.{2,}", ".")
                .replaceAll("^\\.|\\.$", "");
    }

    private String[] tagsAsArray() {
        String[] result = new String[tags.size() * 2];
        for (int i = 0; i < tags.size(); i++) {
            result[i * 2] = tags.get(i).key();
            result[i * 2 + 1] = tags.get(i).value();
        }
        return result;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Metric m)) return false;
        return name.equals(m.name) && tags.equals(m.tags);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, tags);
    }

    @Override
    public String toString() {
        return name + tags;
    }
}
