package com.naturalist.resilience.resilience4j;

import com.naturalist.exception.UnconfiguredResilienceException;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.ResilienceConfig.RetryConfig;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Adapter rejects unconfigured-name lookups with
 * {@link UnconfiguredResilienceException}. An unconfigured strategy is a
 * deployment defect, surfaced loudly at the lookup site rather than absorbed
 * silently by an unprotected fall-back. Being a wiring defect (the app was
 * assembled wrong), the refusal is counted at {@code ERROR}.
 */
class UnconfiguredLookupTest {

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    @BeforeEach
    void bindMeters() {
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void unbindMeters() {
        Metrics.removeRegistry(meters);
    }

    private void assertCountedAtError(String method) {
        Counter refused = meters.find("naturalist.invariant.check")
                .tag("name", "Resilience4jResilience." + method + ".configured")
                .tag("outcome", "violated")
                .counter();
        assertThat(refused).isNotNull();
        assertThat(refused.count()).isEqualTo(1);
        assertThat(refused.getId().getTag("level")).isEqualTo("error");
    }

    private void assertNameCountedAtError(String method) {
        Counter refused = meters.find("naturalist.invariant.check")
                .tag("name", "Resilience4jResilience." + method + ".name")
                .tag("outcome", "violated")
                .counter();
        assertThat(refused).isNotNull();
        assertThat(refused.count()).isEqualTo(1);
        assertThat(refused.getId().getTag("level")).isEqualTo("error");
        assertThat(refused.getId().getTag("kind")).isEqualTo("argument");
    }

    private static Consumer<String> lookup(Resilience adapter, String method) {
        return switch (method) {
            case "retry" -> adapter::retry;
            case "timeout" -> adapter::timeout;
            case "circuitBreaker" -> adapter::circuitBreaker;
            case "bulkhead" -> adapter::bulkhead;
            case "rateLimiter" -> adapter::rateLimiter;
            default -> throw new IllegalArgumentException(method);
        };
    }

    @ParameterizedTest
    @ValueSource(strings = {"retry", "timeout", "circuitBreaker", "bulkhead", "rateLimiter"})
    void nullName_throwsAndIsCounted(String method) {
        Consumer<String> lookup = lookup(new Resilience4jResilience(List.of()), method);

        assertThatThrownBy(() -> lookup.accept(null))
                .isInstanceOf(InvariantViolationException.class);
        assertNameCountedAtError(method);
    }

    @ParameterizedTest
    @ValueSource(strings = {"retry", "timeout", "circuitBreaker", "bulkhead", "rateLimiter"})
    void blankName_throwsAndIsCounted(String method) {
        Consumer<String> lookup = lookup(new Resilience4jResilience(List.of()), method);

        assertThatThrownBy(() -> lookup.accept(" "))
                .isInstanceOf(InvariantViolationException.class);
        assertNameCountedAtError(method);
    }

    @Test
    void retry_unknownName_throws() {
        Resilience adapter = new Resilience4jResilience(List.of());

        assertThatThrownBy(() -> adapter.retry("missing"))
                .isInstanceOf(UnconfiguredResilienceException.class)
                .satisfies(e -> {
                    UnconfiguredResilienceException u = (UnconfiguredResilienceException) e;
                    assertThat(u.primitive()).isEqualTo("retry");
                    assertThat(u.name()).isEqualTo("missing");
                });
        assertCountedAtError("retry");
    }

    @Test
    void timeout_unknownName_throws() {
        Resilience adapter = new Resilience4jResilience(List.of());

        assertThatThrownBy(() -> adapter.timeout("missing"))
                .isInstanceOf(UnconfiguredResilienceException.class)
                .hasMessageContaining("timeout")
                .hasMessageContaining("missing");
        assertCountedAtError("timeout");
    }

    @Test
    void circuitBreaker_unknownName_throws() {
        Resilience adapter = new Resilience4jResilience(List.of());

        assertThatThrownBy(() -> adapter.circuitBreaker("missing"))
                .isInstanceOf(UnconfiguredResilienceException.class)
                .hasMessageContaining("circuit-breaker");
        assertCountedAtError("circuitBreaker");
    }

    @Test
    void bulkhead_unknownName_throws() {
        Resilience adapter = new Resilience4jResilience(List.of());

        assertThatThrownBy(() -> adapter.bulkhead("missing"))
                .isInstanceOf(UnconfiguredResilienceException.class)
                .hasMessageContaining("bulkhead");
        assertCountedAtError("bulkhead");
    }

    @Test
    void rateLimiter_unknownName_throws() {
        Resilience adapter = new Resilience4jResilience(List.of());

        assertThatThrownBy(() -> adapter.rateLimiter("missing"))
                .isInstanceOf(UnconfiguredResilienceException.class)
                .hasMessageContaining("rate-limiter");
        assertCountedAtError("rateLimiter");
    }

    @Test
    void wrongPrimitiveOnConfiguredName_throws() {
        Resilience adapter = new Resilience4jResilience(List.of(
                new RetryConfig("partial", 1, Duration.ofMillis(1))));

        // Retry is configured under "partial"; timeout is not.
        assertThat(adapter.retry("partial")).isNotNull();
        assertThatThrownBy(() -> adapter.timeout("partial"))
                .isInstanceOf(UnconfiguredResilienceException.class);
    }
}
