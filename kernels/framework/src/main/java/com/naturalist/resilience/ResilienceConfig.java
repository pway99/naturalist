package com.naturalist.resilience;

import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observable;

import java.time.Duration;
import java.util.function.Consumer;

/**
 * Value-object configuration for one named resilience primitive. Adapters
 * accept a {@code List<ResilienceConfig>} at assembly time and build the
 * primitive registries from it; nothing here references a specific vendor.
 *
 * <p>The same {@code name} may appear in multiple records of different types —
 * a single named strategy ("catalog.fanout") can combine retry, timeout, and
 * circuit-breaker configuration. Callers reference the strategy by that shared
 * name via {@link Resilient}.
 *
 * <p>Each variant declares {@link #invariants()} so the composition root can
 * walk the constraint graph at assembly time and reject an invalid bundle
 * before the application starts taking traffic. Range bounds catch the kind
 * of typo that produces a one-day timeout or a zero retry count — defects
 * that would otherwise surface as production outages.
 */
public sealed interface ResilienceConfig extends Observable {

    /**
     * Hard ceiling for a synchronous request-path timeout. Anything longer
     * blocks a user-facing thread past the point where retries or a polite
     * error response would be the better answer — those calls belong on an
     * async worker, not in the request path.
     */
    Duration MAX_TIMEOUT = Duration.ofSeconds(2);

    /**
     * Hard ceiling for the narrow class of synchronous calls that ship a
     * binary payload (image upload to Claude vision, S3 PUT). Generous enough
     * for a few-MB JPEG on a slow connection; anything longer should be
     * fire-and-forget on an event handler, not a blocking call.
     */
    Duration MAX_UPLOAD_TIMEOUT = Duration.ofSeconds(30);

    /**
     * Hard ceiling for background work no visitor waits on: a scheduled job, an
     * importer, a batch run. Such a call blocks only its own worker, so it may
     * wait for a slow upstream far longer than a request could; a minute still
     * catches the typo that would hold a worker for an hour. Never a request path.
     */
    Duration MAX_BACKGROUND_TIMEOUT = Duration.ofSeconds(60);

    /**
     * Hard ceiling for circuit-breaker recovery wait. An hour is already
     * long enough to bridge most upstream incidents; anything longer is
     * almost always a typo. Distinct from request timeout — this measures
     * how long the breaker stays open, not how long any one call may run.
     */
    Duration MAX_OPEN_WAIT = Duration.ofHours(1);

    /**
     * Hard ceiling for a rate limiter's refresh period. A minute is already
     * long enough for any legitimate per-minute-or-tighter quota; anything
     * longer belongs on a coarser, out-of-band budget rather than a
     * request-path rate limiter.
     */
    Duration MAX_LIMIT_REFRESH_PERIOD = Duration.ofMinutes(1);

    String name();

    record RetryConfig(String name, int maxAttempts, Duration backoff)
            implements ResilienceConfig {
        @Override
        public Consumer<? extends Constraints> invariants() {
            return (Constraints c) -> c
                    .notBlank(name, "name")
                    .inRange(maxAttempts, 1, 10, "maxAttempts")
                    .inRange(backoff, Duration.ZERO, Duration.ofSeconds(1), "backoff");
        }
    }

    /**
     * Who waits on a timed-out call, which sets the ceiling a {@link TimeoutConfig} may declare.
     * {@link #REQUEST} is the default; the wider classes are the place reviewers push back.
     */
    enum TimeoutClass {
        /** A visitor's request waits on it: {@link #MAX_TIMEOUT}. */
        REQUEST,
        /**
         * A visitor waits on a call that ships a binary payload (image upload, S3 PUT):
         * {@link #MAX_UPLOAD_TIMEOUT}.
         */
        UPLOAD,
        /**
         * No visitor waits: scheduled or batch work on its own worker (a release watch, an
         * importer). {@link #MAX_BACKGROUND_TIMEOUT}. Never a request path.
         */
        BACKGROUND;

        /** The longest timeout this class may declare. */
        public Duration ceiling() {
            return switch (this) {
                case REQUEST -> MAX_TIMEOUT;
                case UPLOAD -> MAX_UPLOAD_TIMEOUT;
                case BACKGROUND -> MAX_BACKGROUND_TIMEOUT;
            };
        }
    }

    /**
     * Timeout for one named call. Defaults to the {@link TimeoutClass#REQUEST} class and its
     * 2-second {@link #MAX_TIMEOUT} ceiling. A call that ships a binary payload declares
     * {@link TimeoutClass#UPLOAD} ({@link #MAX_UPLOAD_TIMEOUT}); work no visitor waits on declares
     * {@link TimeoutClass#BACKGROUND} ({@link #MAX_BACKGROUND_TIMEOUT}). Anything else needing
     * longer than 2 seconds belongs on an event handler or a background worker.
     */
    record TimeoutConfig(String name, Duration duration, TimeoutClass timeoutClass)
            implements ResilienceConfig {

        public TimeoutConfig(String name, Duration duration) {
            this(name, duration, TimeoutClass.REQUEST);
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return (Constraints c) -> c
                    .notBlank(name, "name")
                    .notNull(timeoutClass, "timeoutClass")
                    .inRange(duration, Duration.ofMillis(1),
                            timeoutClass == null ? MAX_TIMEOUT : timeoutClass.ceiling(), "duration");
        }
    }

    record CircuitBreakerConfig(String name,
                                float failureRateThreshold,
                                Duration slowCallDurationThreshold,
                                float slowCallRateThreshold,
                                Duration waitDurationInOpenState,
                                int minimumNumberOfCalls)
            implements ResilienceConfig {
        @Override
        public Consumer<? extends Constraints> invariants() {
            return (Constraints c) -> c
                    .notBlank(name, "name")
                    .inRange(failureRateThreshold, 1.0f, 100.0f, "failureRateThreshold")
                    .inRange(slowCallDurationThreshold, Duration.ofMillis(1), MAX_UPLOAD_TIMEOUT, "slowCallDurationThreshold")
                    .inRange(slowCallRateThreshold, 1.0f, 100.0f, "slowCallRateThreshold")
                    .inRange(waitDurationInOpenState, Duration.ofMillis(1), MAX_OPEN_WAIT, "waitDurationInOpenState")
                    .inRange(minimumNumberOfCalls, 1, 10_000, "minimumNumberOfCalls");
        }
    }

    record BulkheadConfig(String name, int maxConcurrentCalls, Duration maxWaitDuration)
            implements ResilienceConfig {
        @Override
        public Consumer<? extends Constraints> invariants() {
            return (Constraints c) -> c
                    .notBlank(name, "name")
                    .inRange(maxConcurrentCalls, 1, 10_000, "maxConcurrentCalls")
                    .inRange(maxWaitDuration, Duration.ZERO, Duration.ofMinutes(1), "maxWaitDuration");
        }
    }

    /**
     * Caps calls to {@code limitForPeriod} within each {@code limitRefreshPeriod}
     * window. A call that arrives after the window's budget is exhausted waits
     * up to {@code timeoutDuration} for the next window before the adapter
     * rejects it.
     */
    record RateLimiterConfig(String name, int limitForPeriod, Duration limitRefreshPeriod, Duration timeoutDuration)
            implements ResilienceConfig {
        @Override
        public Consumer<? extends Constraints> invariants() {
            return (Constraints c) -> c
                    .notBlank(name, "name")
                    .inRange(limitForPeriod, 1, 10_000, "limitForPeriod")
                    .inRange(limitRefreshPeriod, Duration.ofMillis(1), MAX_LIMIT_REFRESH_PERIOD, "limitRefreshPeriod")
                    .inRange(timeoutDuration, Duration.ZERO, Duration.ofMinutes(1), "timeoutDuration");
        }
    }
}
