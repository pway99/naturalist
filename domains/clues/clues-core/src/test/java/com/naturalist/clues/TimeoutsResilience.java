package com.naturalist.clues;

import com.naturalist.resilience.Bulkhead;
import com.naturalist.resilience.BulkheadFullException;
import com.naturalist.resilience.CircuitBreaker;
import com.naturalist.resilience.RateLimiter;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Retry;
import com.naturalist.resilience.Timeout;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/** {@link Resilience#noOp()}, except for the timeouts and bulkheads a test names: a database that is down, slow or busy. */
final class TimeoutsResilience implements Resilience {

    private final Map<String, Timeout> timeouts;
    private final Map<String, Bulkhead> bulkheads;

    TimeoutsResilience(Map<String, Timeout> timeouts) {
        this(timeouts, Map.of());
    }

    TimeoutsResilience(Map<String, Timeout> timeouts, Map<String, Bulkhead> bulkheads) {
        this.timeouts = Map.copyOf(timeouts);
        this.bulkheads = Map.copyOf(bulkheads);
    }

    /** Every call fails. */
    static Timeout failing() {
        return new Calls() {
            @Override
            public <T> T execute(Supplier<T> supplier) {
                throw new IllegalStateException("records down");
            }
        };
    }

    /** Every call takes at least {@code delay}. */
    static Timeout slow(Duration delay) {
        return new Calls() {
            @Override
            public <T> T execute(Supplier<T> supplier) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("interrupted", e);
                }
                return supplier.get();
            }
        };
    }

    /** A real one: the call runs on a thread of its own, and is given up after {@code ceiling}. */
    static Timeout real(Duration ceiling) {
        return new Calls() {
            @Override
            public <T> T execute(Supplier<T> supplier) {
                try (ExecutorService worker = Executors.newVirtualThreadPerTaskExecutor()) {
                    Future<T> future = worker.submit(supplier::get);
                    try {
                        return future.get(ceiling.toMillis(), TimeUnit.MILLISECONDS);
                    } catch (TimeoutException e) {
                        future.cancel(true);
                        throw new IllegalStateException("timed out", e);
                    } catch (ExecutionException e) {
                        throw new IllegalStateException(e.getCause());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(e);
                    }
                }
            }
        };
    }

    /** Every call says that it has begun, and then waits to be let go. */
    static Timeout held(CountDownLatch begun, CountDownLatch released) {
        return new Calls() {
            @Override
            public <T> T execute(Supplier<T> supplier) {
                begun.countDown();
                await(released);
                return supplier.get();
            }
        };
    }

    /** Gives a call up once {@code begun} says so and, as the app's own timeout does, leaves its work running. */
    static Timeout abandoning(CountDownLatch begun) {
        return new Calls() {
            @Override
            public <T> T execute(Supplier<T> supplier) {
                Thread.startVirtualThread(supplier::get);
                await(begun);
                throw new IllegalStateException("timed out");
            }
        };
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(30, TimeUnit.SECONDS)) throw new IllegalStateException("never let go");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted", e);
        }
    }

    /** A bulkhead that refuses at once when no permit is free, and tells a test how many are. */
    static final class Permits implements Bulkhead {

        private final Semaphore permits;

        Permits(int permits) {
            this.permits = new Semaphore(permits);
        }

        int free() {
            return permits.availablePermits();
        }

        /** Whether a permit is free, or comes back in good time. */
        boolean comeBack() throws InterruptedException {
            return permits.tryAcquire(30, TimeUnit.SECONDS);
        }

        @Override
        public <T> T execute(Supplier<T> supplier) {
            if (!permits.tryAcquire()) throw new BulkheadFullException("full");
            try {
                return supplier.get();
            } finally {
                permits.release();
            }
        }

        @Override
        public void execute(Runnable runnable) {
            execute(() -> {
                runnable.run();
                return null;
            });
        }
    }

    private abstract static class Calls implements Timeout {
        @Override
        public void execute(Runnable runnable) {
            execute(() -> {
                runnable.run();
                return null;
            });
        }
    }

    @Override
    public Timeout timeout(String name) {
        Timeout chosen = timeouts.get(name);
        return chosen == null ? Resilience.noOp().timeout(name) : chosen;
    }

    @Override
    public Retry retry(String name) {
        return Resilience.noOp().retry(name);
    }

    @Override
    public CircuitBreaker circuitBreaker(String name) {
        return Resilience.noOp().circuitBreaker(name);
    }

    @Override
    public Bulkhead bulkhead(String name) {
        Bulkhead chosen = bulkheads.get(name);
        return chosen == null ? Resilience.noOp().bulkhead(name) : chosen;
    }

    @Override
    public RateLimiter rateLimiter(String name) {
        return Resilience.noOp().rateLimiter(name);
    }

    @Override
    public Set<String> retryNames() {
        return Set.of();
    }

    @Override
    public Set<String> timeoutNames() {
        return timeouts.keySet();
    }

    @Override
    public Set<String> circuitBreakerNames() {
        return Set.of();
    }

    @Override
    public Set<String> bulkheadNames() {
        return bulkheads.keySet();
    }

    @Override
    public Set<String> rateLimiterNames() {
        return Set.of();
    }
}
