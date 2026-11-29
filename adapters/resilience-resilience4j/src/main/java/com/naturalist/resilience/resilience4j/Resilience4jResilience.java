package com.naturalist.resilience.resilience4j;

import com.naturalist.exception.UnconfiguredResilienceException;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.Bulkhead;
import com.naturalist.resilience.CircuitBreaker;
import com.naturalist.resilience.RateLimiter;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.ResilienceConfig;
import com.naturalist.resilience.Retry;
import com.naturalist.resilience.Timeout;
import com.naturalist.resilience.ResilienceConfig.BulkheadConfig;
import com.naturalist.resilience.ResilienceConfig.CircuitBreakerConfig;
import com.naturalist.resilience.ResilienceConfig.RateLimiterConfig;
import com.naturalist.resilience.ResilienceConfig.RetryConfig;
import com.naturalist.resilience.ResilienceConfig.TimeoutConfig;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Bridges {@link Resilience} to Resilience4j. Constructed from a list of
 * {@link ResilienceConfig} records — one composition-root call walks every
 * config's invariants via the framework {@link Observer} and the resulting
 * adapter is immutable post-construction.
 *
 * <p>Lookup by an unknown name throws
 * {@link UnconfiguredResilienceException}. An unconfigured strategy is a
 * deployment defect — the composition root never registered configs for a
 * name domain code referenced — and the adapter refuses to serve an
 * unprotected fall-back. Resilience4j's own metrics cover the configured paths.
 */
public final class Resilience4jResilience implements Resilience {

    private final Map<String, Retry> retries;
    private final Map<String, Timeout> timeouts;
    private static final Observer observer = Observer.forClass(Resilience4jResilience.class);

    private final Map<String, CircuitBreaker> breakers;
    private final Map<String, Bulkhead> bulkheads;
    private final Map<String, RateLimiter> rateLimiters;

    public Resilience4jResilience(List<ResilienceConfig> configs) {
        MethodObserver methodObserver = observer.forMethod("constructor");
        methodObserver.arguments(c -> c.notNull(configs, "configs"))
                .throwWhenInvalid();
        methodObserver.arguments(c -> {
            for (int i = 0; i < configs.size(); i++) {
                c.observable(configs.get(i), Function.identity(), "configs[" + i + "]");
            }
        }).throwWhenInvalid();

        RetryRegistry retryRegistry = RetryRegistry.ofDefaults();
        TimeLimiterRegistry timeLimiterRegistry = TimeLimiterRegistry.ofDefaults();
        CircuitBreakerRegistry breakerRegistry = CircuitBreakerRegistry.ofDefaults();
        BulkheadRegistry bulkheadRegistry = BulkheadRegistry.ofDefaults();
        RateLimiterRegistry rateLimiterRegistry = RateLimiterRegistry.ofDefaults();

        Map<String, Retry> retryMap = new HashMap<>();
        Map<String, Timeout> timeoutMap = new HashMap<>();
        Map<String, CircuitBreaker> breakerMap = new HashMap<>();
        Map<String, Bulkhead> bulkheadMap = new HashMap<>();
        Map<String, RateLimiter> rateLimiterMap = new HashMap<>();

        for (ResilienceConfig config : configs) {
            switch (config) {
                case RetryConfig c -> retryMap.put(
                        c.name(),
                        new Resilience4jRetry(retryRegistry.retry(c.name(), toR4j(c))));
                case TimeoutConfig c -> timeoutMap.put(
                        c.name(),
                        new Resilience4jTimeout(timeLimiterRegistry.timeLimiter(c.name(), toR4j(c))));
                case CircuitBreakerConfig c -> breakerMap.put(
                        c.name(),
                        new Resilience4jCircuitBreaker(breakerRegistry.circuitBreaker(c.name(), toR4j(c))));
                case BulkheadConfig c -> bulkheadMap.put(
                        c.name(),
                        new Resilience4jBulkhead(bulkheadRegistry.bulkhead(c.name(), toR4j(c))));
                case RateLimiterConfig c -> rateLimiterMap.put(
                        c.name(),
                        new Resilience4jRateLimiter(rateLimiterRegistry.rateLimiter(c.name(), toR4j(c)), toR4j(c)));
            }
        }

        this.retries = Map.copyOf(retryMap);
        this.timeouts = Map.copyOf(timeoutMap);
        this.breakers = Map.copyOf(breakerMap);
        this.bulkheads = Map.copyOf(bulkheadMap);
        this.rateLimiters = Map.copyOf(rateLimiterMap);
    }

    @Override
    public Retry retry(String name) {
        Retry r = retries.get(name);
        if (observer.state("retry", i -> i.notNull(r, "configured")).observe(Level.WARN).isNotValid()) {
            throw new UnconfiguredResilienceException("retry", name);
        }
        return r;
    }

    @Override
    public Timeout timeout(String name) {
        Timeout t = timeouts.get(name);
        if (observer.state("timeout", i -> i.notNull(t, "configured")).observe(Level.WARN).isNotValid()) {
            throw new UnconfiguredResilienceException("timeout", name);
        }
        return t;
    }

    @Override
    public CircuitBreaker circuitBreaker(String name) {
        CircuitBreaker b = breakers.get(name);
        if (observer.state("circuitBreaker", i -> i.notNull(b, "configured")).observe(Level.WARN).isNotValid()) {
            throw new UnconfiguredResilienceException("circuit-breaker", name);
        }
        return b;
    }

    @Override
    public Bulkhead bulkhead(String name) {
        Bulkhead b = bulkheads.get(name);
        if (observer.state("bulkhead", i -> i.notNull(b, "configured")).observe(Level.WARN).isNotValid()) {
            throw new UnconfiguredResilienceException("bulkhead", name);
        }
        return b;
    }

    @Override
    public RateLimiter rateLimiter(String name) {
        RateLimiter r = rateLimiters.get(name);
        if (observer.state("rateLimiter", i -> i.notNull(r, "configured")).observe(Level.WARN).isNotValid()) {
            throw new UnconfiguredResilienceException("rate-limiter", name);
        }
        return r;
    }

    @Override
    public Set<String> retryNames() {
        return retries.keySet();
    }

    @Override
    public Set<String> timeoutNames() {
        return timeouts.keySet();
    }

    @Override
    public Set<String> circuitBreakerNames() {
        return breakers.keySet();
    }

    @Override
    public Set<String> bulkheadNames() {
        return bulkheads.keySet();
    }

    @Override
    public Set<String> rateLimiterNames() {
        return rateLimiters.keySet();
    }

    static io.github.resilience4j.retry.RetryConfig toR4j(RetryConfig c) {
        return io.github.resilience4j.retry.RetryConfig.custom()
                .maxAttempts(c.maxAttempts())
                .waitDuration(c.backoff())
                .build();
    }

    static TimeLimiterConfig toR4j(TimeoutConfig c) {
        return TimeLimiterConfig.custom()
                .timeoutDuration(c.duration())
                .cancelRunningFuture(true)
                .build();
    }

    static io.github.resilience4j.circuitbreaker.CircuitBreakerConfig toR4j(CircuitBreakerConfig c) {
        return io.github.resilience4j.circuitbreaker.CircuitBreakerConfig.custom()
                .failureRateThreshold(c.failureRateThreshold())
                .slowCallDurationThreshold(c.slowCallDurationThreshold())
                .slowCallRateThreshold(c.slowCallRateThreshold())
                .waitDurationInOpenState(c.waitDurationInOpenState())
                .minimumNumberOfCalls(c.minimumNumberOfCalls())
                .build();
    }

    static io.github.resilience4j.bulkhead.BulkheadConfig toR4j(BulkheadConfig c) {
        return io.github.resilience4j.bulkhead.BulkheadConfig.custom()
                .maxConcurrentCalls(c.maxConcurrentCalls())
                .maxWaitDuration(c.maxWaitDuration())
                .build();
    }

    static io.github.resilience4j.ratelimiter.RateLimiterConfig toR4j(RateLimiterConfig c) {
        return io.github.resilience4j.ratelimiter.RateLimiterConfig.custom()
                .limitForPeriod(c.limitForPeriod())
                .limitRefreshPeriod(c.limitRefreshPeriod())
                .timeoutDuration(c.timeoutDuration())
                .build();
    }
}
