package com.naturalist.resilience.resilience4j;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.resilience.Bulkhead;
import com.naturalist.resilience.CircuitBreaker;
import com.naturalist.resilience.RateLimitExceededException;
import com.naturalist.resilience.RateLimiter;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Retry;
import com.naturalist.resilience.Timeout;
import com.naturalist.resilience.ResilienceConfig.BulkheadConfig;
import com.naturalist.resilience.ResilienceConfig.CircuitBreakerConfig;
import com.naturalist.resilience.ResilienceConfig.RateLimiterConfig;
import com.naturalist.resilience.ResilienceConfig.RetryConfig;
import com.naturalist.resilience.ResilienceConfig.TimeoutConfig;
import com.naturalist.test.observability.ObserverCounts;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Resilience4jResilienceTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void retry_executesNAttemptsOnTransientFailure() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new RetryConfig("flaky", 3, Duration.ofMillis(1))));

        AtomicInteger attempts = new AtomicInteger();
        String result = resilience.retry("flaky").execute(() -> {
            if (attempts.incrementAndGet() < 3) {
                throw new IllegalStateException("transient");
            }
            return "ok";
        });

        assertThat(result).isEqualTo("ok");
        assertThat(attempts).hasValue(3);
    }

    @Test
    void retry_givesUpAfterMaxAttempts() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new RetryConfig("doomed", 2, Duration.ofMillis(1))));

        AtomicInteger attempts = new AtomicInteger();
        Retry retry = resilience.retry("doomed");

        assertThatThrownBy(() -> retry.execute(() -> {
            attempts.incrementAndGet();
            throw new IllegalStateException("permanent");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(attempts).hasValue(2);
    }

    @Test
    void timeout_firesAfterConfiguredDuration() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new TimeoutConfig("slow", Duration.ofMillis(50))));

        Timeout timeout = resilience.timeout("slow");

        assertThatThrownBy(() -> timeout.execute(() -> {
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "should-not-return";
        })).isInstanceOf(Resilience4jTimeout.ResilienceTimeoutException.class);

        assertThat(counts.violations("Resilience4jTimeout.execute.timedCall[slow]")).hasSize(1);
    }

    @Test
    void timeout_aCallThatFails_isCountedUnderItsStrategy() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new TimeoutConfig("quick", Duration.ofSeconds(2))));

        assertThatThrownBy(() -> resilience.timeout("quick").execute(() -> {
            throw new IllegalStateException("broken");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(counts.violations("Resilience4jTimeout.execute.timedCall[quick]")).hasSize(1);
    }

    @Test
    void timeout_returnsResultWhenWithinDuration() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new TimeoutConfig("quick", Duration.ofMillis(500))));

        String result = resilience.timeout("quick").execute(() -> "fast");

        assertThat(result).isEqualTo("fast");
    }

    @Test
    void circuitBreaker_opensAfterThreshold() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new CircuitBreakerConfig("trippy",
                        50.0f,
                        Duration.ofSeconds(10),
                        100.0f,
                        Duration.ofSeconds(60),
                        4)));

        CircuitBreaker breaker = resilience.circuitBreaker("trippy");

        for (int i = 0; i < 4; i++) {
            try {
                breaker.execute(() -> {
                    throw new IllegalStateException("fail");
                });
            } catch (IllegalStateException ignored) {
                // expected — counts toward the breaker's failure rate
            }
        }

        assertThatThrownBy(() -> breaker.execute(() -> "after-open"))
                .isInstanceOf(CallNotPermittedException.class);
    }

    @Test
    void registeredNames_groupedByPrimitive() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new RetryConfig("flaky", 3, Duration.ofMillis(1)),
                new TimeoutConfig("slow", Duration.ofMillis(50)),
                new TimeoutConfig("snappy", Duration.ofMillis(50)),
                new CircuitBreakerConfig("trippy",
                        50.0f,
                        Duration.ofSeconds(10),
                        100.0f,
                        Duration.ofSeconds(60),
                        4),
                new BulkheadConfig("narrow", 1, Duration.ZERO),
                new RateLimiterConfig("throttled", 2, Duration.ofSeconds(1), Duration.ZERO)));

        assertThat(resilience.retryNames()).containsExactly("flaky");
        assertThat(resilience.timeoutNames()).containsExactlyInAnyOrder("slow", "snappy");
        assertThat(resilience.circuitBreakerNames()).containsExactly("trippy");
        assertThat(resilience.bulkheadNames()).containsExactly("narrow");
        assertThat(resilience.rateLimiterNames()).containsExactly("throttled");
    }

    @Test
    void registeredNames_emptyWhenNothingRegistered() {
        Resilience resilience = new Resilience4jResilience(List.of());

        assertThat(resilience.retryNames()).isEmpty();
        assertThat(resilience.timeoutNames()).isEmpty();
        assertThat(resilience.circuitBreakerNames()).isEmpty();
        assertThat(resilience.bulkheadNames()).isEmpty();
        assertThat(resilience.rateLimiterNames()).isEmpty();
    }

    @Test
    void rateLimiter_permitsUpToLimitThenRejects() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new RateLimiterConfig("throttled", 2, Duration.ofSeconds(1), Duration.ZERO)));

        RateLimiter rateLimiter = resilience.rateLimiter("throttled");

        assertThat(rateLimiter.execute(() -> "first")).isEqualTo("first");
        assertThat(rateLimiter.execute(() -> "second")).isEqualTo("second");

        assertThatThrownBy(() -> rateLimiter.execute(() -> "third"))
                .isInstanceOf(RateLimitExceededException.class);

        assertThat(counts.violations("Resilience4jRateLimiter.execute.withinRate[throttled]")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("warn"));
    }

    @Test
    void bulkhead_rejectsBeyondCapacity() throws Exception {
        Resilience resilience = new Resilience4jResilience(List.of(
                new BulkheadConfig("narrow", 1, Duration.ZERO)));

        Bulkhead bulkhead = resilience.bulkhead("narrow");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch holdInside = new CountDownLatch(1);
        CountDownLatch insideStarted = new CountDownLatch(1);

        try {
            Future<String> first = pool.submit(() -> bulkhead.execute(() -> {
                insideStarted.countDown();
                try {
                    holdInside.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return "first";
            }));

            insideStarted.await();

            Future<String> second = pool.submit(() -> {
                try (ObserverCounts.Binding ignored = counts.bind()) {
                    return bulkhead.execute(() -> "second");
                }
            });

            assertThatThrownBy(second::get)
                    .hasCauseInstanceOf(com.naturalist.resilience.BulkheadFullException.class)
                    .cause().hasMessageContaining("narrow");

            holdInside.countDown();
            assertThat(first.get()).isEqualTo("first");
        } finally {
            pool.shutdownNow();
        }

        assertThat(counts.violations("Resilience4jBulkhead.execute.withinCapacity[narrow]")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("warn"));
    }

    @Test
    void rateLimiter_forKey_givesEachKeyItsOwnBudget() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new RateLimiterConfig("per-client", 1, Duration.ofMinutes(1), Duration.ZERO)));
        RateLimiter strategy = resilience.rateLimiter("per-client");

        assertThat(strategy.forKey("10.0.0.1").execute(() -> "a1")).isEqualTo("a1");
        // A second key has its own budget: 10.0.0.1 spending its permit left this one untouched.
        assertThat(strategy.forKey("10.0.0.2").execute(() -> "b1")).isEqualTo("b1");

        assertThatThrownBy(() -> strategy.forKey("10.0.0.1").execute(() -> "a2"))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("per-client")
                .hasMessageNotContaining("10.0.0.1");
        // forKey on a keyed limiter returns that same limiter, not a fresh "ignored" budget:
        // 10.0.0.2's one permit is spent, so this is refused.
        assertThatThrownBy(() -> strategy.forKey("10.0.0.2").forKey("ignored").execute(() -> "b2"))
                .isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void rateLimiter_forKey_isIndependentOfTheUnkeyedBudget() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new RateLimiterConfig("paired", 1, Duration.ofMinutes(1), Duration.ZERO)));
        RateLimiter strategy = resilience.rateLimiter("paired");

        assertThat(strategy.execute(() -> "global")).isEqualTo("global");
        assertThat(strategy.forKey("k").execute(() -> "keyed")).isEqualTo("keyed");

        assertThatThrownBy(() -> strategy.execute(() -> "global-2"))
                .isInstanceOf(RateLimitExceededException.class);
        assertThatThrownBy(() -> strategy.forKey("k").execute(() -> "keyed-2"))
                .isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void rateLimiter_forKey_refusesABlankKey() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new RateLimiterConfig("strict", 1, Duration.ofSeconds(1), Duration.ZERO)));

        assertThatThrownBy(() -> resilience.rateLimiter("strict").forKey(" "))
                .isInstanceOf(com.naturalist.exception.InvariantViolationException.class);
    }

    @Test
    void bulkhead_releasesPermit_whenTheSupplierThrows() {
        Resilience resilience = new Resilience4jResilience(List.of(new BulkheadConfig("narrow", 1, Duration.ZERO)));
        Bulkhead bulkhead = resilience.bulkhead("narrow");
        assertThatThrownBy(() -> bulkhead.execute(() -> {
            throw new IllegalStateException("vision failed");
        }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(bulkhead.execute(() -> "next")).isEqualTo("next");
    }

    /**
     * One strategy's slow calls must not spend another strategy's deadline. A worker keeps running
     * after its caller has timed out, so a burst of stuck calls outlives its own timeouts.
     */
    @Test
    void timeout_aBurstOfBlockedCalls_doesNotEatAnotherCallsDeadline() throws Exception {
        Resilience resilience = new Resilience4jResilience(List.of(
                new TimeoutConfig("stuck", Duration.ofSeconds(2)),
                new TimeoutConfig("other", Duration.ofMillis(500))));
        int held = Math.max(2, Runtime.getRuntime().availableProcessors());
        CountDownLatch running = new CountDownLatch(held);
        CountDownLatch release = new CountDownLatch(1);

        try (ExecutorService callers = Executors.newVirtualThreadPerTaskExecutor()) {
            try {
                for (int i = 0; i < held * 2; i++) {
                    callers.submit(() -> resilience.timeout("stuck").execute(() -> {
                        running.countDown();
                        try {
                            release.await();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        return "stuck";
                    }));
                }
                assertThat(running.await(5, TimeUnit.SECONDS)).isTrue();

                assertThat(resilience.timeout("other").execute(() -> "ran")).isEqualTo("ran");
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void execute_refusesAMissingCall_countedUnderItsStrategysClass() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new RetryConfig("s", 2, Duration.ofMillis(1)),
                new TimeoutConfig("s", Duration.ofSeconds(1)),
                new CircuitBreakerConfig("s", 50f, Duration.ofSeconds(1), 50f, Duration.ofSeconds(1), 5)));

        assertThatThrownBy(() -> resilience.retry("s").execute((Supplier<String>) null))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> resilience.retry("s").execute((Runnable) null))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> resilience.circuitBreaker("s").execute((Supplier<String>) null))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> resilience.circuitBreaker("s").execute((Runnable) null))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> resilience.timeout("s").execute((Runnable) null))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(counts.violations("Resilience4jRetry.execute.supplier")).hasSize(1);
        assertThat(counts.violations("Resilience4jRetry.execute.runnable")).hasSize(1);
        assertThat(counts.violations("Resilience4jCircuitBreaker.execute.supplier")).hasSize(1);
        assertThat(counts.violations("Resilience4jCircuitBreaker.execute.runnable")).hasSize(1);
        assertThat(counts.violations("Resilience4jTimeout.execute.runnable")).hasSize(1);
    }
}
