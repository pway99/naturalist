package com.naturalist.resilience;

import com.naturalist.observability.Observer;

import java.util.Set;
import java.util.function.Supplier;

/**
 * Default {@link Resilience} that runs every supplier unprotected. The intended
 * use is unit tests and composition roots that have not yet wired a production
 * adapter — its existence is itself the signal, visible at the call site
 * ({@code Resilience.noOp()}).
 *
 * <p>Production adapters reject unconfigured names by throwing
 * {@link com.naturalist.exception.UnconfiguredResilienceException}; this no-op
 * does not, because its whole purpose is to run unprotected.
 */
final class NoOpResilience implements Resilience {

    static final NoOpResilience INSTANCE = new NoOpResilience();

    private NoOpResilience() {
    }

    @Override
    public Retry retry(String name) {
        return Unprotected.INSTANCE;
    }

    @Override
    public Timeout timeout(String name) {
        return Unprotected.INSTANCE;
    }

    @Override
    public CircuitBreaker circuitBreaker(String name) {
        return Unprotected.INSTANCE;
    }

    @Override
    public Bulkhead bulkhead(String name) {
        return Unprotected.INSTANCE;
    }

    @Override
    public RateLimiter rateLimiter(String name) {
        return Unprotected.INSTANCE;
    }

    @Override
    public Set<String> retryNames() {
        return Set.of();
    }

    @Override
    public Set<String> timeoutNames() {
        return Set.of();
    }

    @Override
    public Set<String> circuitBreakerNames() {
        return Set.of();
    }

    @Override
    public Set<String> bulkheadNames() {
        return Set.of();
    }

    @Override
    public Set<String> rateLimiterNames() {
        return Set.of();
    }

    /** Every strategy at once: each runs what it is given, unprotected. */
    private enum Unprotected implements Retry, Timeout, CircuitBreaker, Bulkhead, RateLimiter {
        INSTANCE;

        private static final Observer observer = Observer.forClass(Unprotected.class);

        @Override
        public <T> T execute(Supplier<T> supplier) {
            observer.arguments("execute", i -> i.notNull(supplier, "supplier")).throwWhenInvalid();
            return supplier.get();
        }

        @Override
        public void execute(Runnable runnable) {
            observer.arguments("execute", i -> i.notNull(runnable, "runnable")).throwWhenInvalid();
            runnable.run();
        }

        @Override
        public RateLimiter forKey(String key) {
            return this;
        }
    }
}
