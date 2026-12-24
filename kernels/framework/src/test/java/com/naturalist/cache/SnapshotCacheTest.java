package com.naturalist.cache;

import com.naturalist.ddd.DomainEvent;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
import com.naturalist.ddd.ValueObject;
import com.naturalist.events.DomainEvents;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.MeterNames;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SnapshotCacheTest {

    private static final Duration LONG_DELAY = Duration.ofHours(1);
    private static final int EMPTY_VALUE = -1;
    private static final Count EMPTY = new Count(EMPTY_VALUE);

    record Changed(int number) implements DomainEvent {
        @Override
        public Consumer<Constraints> invariants() {
            return c -> {
            };
        }
    }

    /** The cached value: valid when it is not below the empty value. */
    record Count(int value) implements ValueObject {
        @Override
        public Consumer<Constraints> invariants() {
            return c -> c.isTrue(value >= EMPTY_VALUE, "notBelowEmpty");
        }
    }

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final DomainEvents events = DomainEvents.immediate();
    private final AtomicInteger builds = new AtomicInteger();

    @BeforeEach
    void bindMeters() {
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void unbindMeters() {
        // The global registry outlives the test; leave no cache meter behind for other tests' registries to replay.
        Metrics.globalRegistry.getMeters().stream()
                .filter(m -> m.getId().getName().startsWith("naturalist.cache."))
                .forEach(Metrics.globalRegistry::remove);
        Metrics.removeRegistry(meters);
    }

    private SnapshotCache<Count> start(Supplier<Integer> build) {
        return SnapshotCache.start(CacheName.of("test-snapshot"), SnapshotCacheTest.class, EMPTY, () -> {
            Integer value = build.get();
            return value == null ? null : new Count(value);
        }, Count::value, events, List.of(Changed.class), LONG_DELAY);
    }

    private double failed() {
        return meters.find(MeterNames.CACHE_BUILDS).tag(MeterNames.CACHE, "test-snapshot")
                .tag(MeterNames.OUTCOME, MeterNames.FAILED).counter().count();
    }

    @Test
    void start_buildsOnce_andGetAnswersIt() {
        SnapshotCache<Count> cache = start(builds::incrementAndGet);

        assertThat(cache.get().value()).isEqualTo(1);
        assertThat(builds).hasValue(1);
    }

    @Test
    void event_rebuilds() {
        SnapshotCache<Count> cache = start(builds::incrementAndGet);

        events.publish(new Changed(1));

        assertThat(cache.get().value()).isEqualTo(2);
    }

    @Test
    void read_duringRebuild_answersOldValue() throws InterruptedException {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        SnapshotCache<Count> cache = start(() -> {
            int n = builds.incrementAndGet();
            if (n == 2) {
                entered.countDown();
                try {
                    release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return n;
        });
        Thread publisher = new Thread(() -> events.publish(new Changed(1)));
        publisher.start();
        try {
            assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();

            assertThat(cache.get().value()).isEqualTo(1);
        } finally {
            release.countDown();
            publisher.join(10_000);
        }
        assertThat(publisher.isAlive()).isFalse();
        assertThat(cache.get().value()).isEqualTo(2);
    }

    @Test
    void eventDuringBuild_causesExactlyOneMoreBuild() {
        SnapshotCache<Count> cache = start(() -> {
            int n = builds.incrementAndGet();
            if (n == 2) {
                events.publish(new Changed(1));
                events.publish(new Changed(2));
            }
            return n;
        });

        events.publish(new Changed(0));

        assertThat(builds).hasValue(3);
        assertThat(cache.get().value()).isEqualTo(3);
    }

    @Test
    void failedBuild_keepsOldValue_andCountsFailure() {
        SnapshotCache<Count> cache = start(() -> {
            int n = builds.incrementAndGet();
            if (n == 2) {
                throw new IllegalStateException("down");
            }
            return n;
        });

        events.publish(new Changed(1));

        assertThat(cache.get().value()).isEqualTo(1);
        assertThat(failed()).isEqualTo(1.0);

        events.publish(new Changed(2));

        assertThat(cache.get().value()).isEqualTo(3);
    }

    @Test
    void nullBuild_keepsOldValue_andCountsFailure() {
        SnapshotCache<Count> cache = start(() -> builds.incrementAndGet() == 2 ? null : builds.get());

        events.publish(new Changed(1));

        assertThat(cache.get().value()).isEqualTo(1);
        assertThat(failed()).isEqualTo(1.0);
    }

    @Test
    void failedBuild_noticedInTheOwnersScope() {
        start(() -> {
            throw new IllegalStateException("down");
        });

        double caught = meters.find(MeterNames.CHECK).tag(MeterNames.KIND, "caught")
                .tag(MeterNames.CLASS, "SnapshotCacheTest").tag(MeterNames.METHOD, "rebuild")
                .tag(MeterNames.NAME, "SnapshotCacheTest.rebuild.build").counters().stream()
                .mapToDouble(c -> c.count()).sum();
        assertThat(caught).isEqualTo(1.0);
    }

    @Test
    void firstBuildFails_failureIsAnIncreaseOverZero() {
        start(() -> {
            throw new IllegalStateException("down");
        });

        assertThat(failed()).isEqualTo(1.0);
        assertThat(meters.find(MeterNames.CACHE_BUILDS).tag(MeterNames.CACHE, "test-snapshot")
                .tag(MeterNames.OUTCOME, MeterNames.SUCCEEDED).counter().count()).isZero();
    }

    @Test
    void entriesThatThrows_readsNaN_andIsNoticed() {
        SnapshotCache.start(CacheName.of("test-snapshot"), SnapshotCacheTest.class, EMPTY, () -> new Count(7),
                value -> {
                    throw new IllegalStateException("cannot count");
                }, events, List.of(Changed.class), LONG_DELAY);

        assertThat(meters.find(MeterNames.CACHE_ENTRIES).tag(MeterNames.CACHE, "test-snapshot").gauge().value())
                .isNaN();
        double caught = meters.find(MeterNames.CHECK).tag(MeterNames.KIND, "caught")
                .tag(MeterNames.NAME, "SnapshotCache.entriesCount.entries").counters().stream()
                .mapToDouble(c -> c.count()).sum();
        assertThat(caught).isEqualTo(1.0);
    }

    @Test
    void alwaysFailingAfterGood_keepsValue_noRetryScheduled() {
        SnapshotCache<Count> cache = start(() -> {
            int n = builds.incrementAndGet();
            if (n > 1) {
                throw new IllegalStateException("down");
            }
            return n;
        });

        events.publish(new Changed(1));
        events.publish(new Changed(2));
        events.publish(new Changed(3));

        assertThat(cache.get().value()).isEqualTo(1);
        assertThat(failed()).isEqualTo(3.0);
        assertThat(cache.retryPending()).isFalse();
    }

    @Test
    void firstBuildFails_emptyAnswers_oneRetryScheduled() {
        SnapshotCache<Count> cache = start(() -> {
            throw new IllegalStateException("down");
        });

        assertThat(cache.get().value()).isEqualTo(EMPTY_VALUE);
        assertThat(cache.retryPending()).isTrue();
    }

    @Test
    void retryFirstBuild_buildsAndClearsPending() {
        SnapshotCache<Count> cache = start(() -> {
            int n = builds.incrementAndGet();
            if (n == 1) {
                throw new IllegalStateException("down");
            }
            return n;
        });

        cache.retryFirstBuild();

        assertThat(cache.get().value()).isEqualTo(2);
        assertThat(cache.retryPending()).isFalse();
    }

    @Test
    void retryFirstBuild_secondCall_doesNothing() {
        SnapshotCache<Count> cache = start(() -> {
            builds.incrementAndGet();
            throw new IllegalStateException("down");
        });

        cache.retryFirstBuild();
        cache.retryFirstBuild();

        assertThat(builds).hasValue(2);
        assertThat(cache.retryPending()).isFalse();
    }

    @Test
    void successfulEventBuild_cancelsRetry() {
        SnapshotCache<Count> cache = start(() -> {
            int n = builds.incrementAndGet();
            if (n == 1) {
                throw new IllegalStateException("down");
            }
            return n;
        });
        assertThat(cache.retryPending()).isTrue();

        events.publish(new Changed(1));

        assertThat(cache.get().value()).isEqualTo(2);
        assertThat(cache.retryPending()).isFalse();
    }

    @Test
    void eventPublishedDuringFirstBuild_notDelivered() {
        SnapshotCache<Count> cache = start(() -> {
            events.publish(new Changed(1));
            return builds.incrementAndGet();
        });

        assertThat(builds).hasValue(1);
        assertThat(cache.get().value()).isEqualTo(1);
    }

    @Test
    void meters_carryName() {
        SnapshotCache<Count> cache = SnapshotCache.start(CacheName.of("test-snapshot"), SnapshotCacheTest.class, EMPTY,
                () -> new Count(7), Count::value, events, List.of(Changed.class));

        assertThat(cache.get().value()).isEqualTo(7);
        assertThat(meters.find(MeterNames.CACHE_ENTRIES).tag(MeterNames.CACHE, "test-snapshot")
                .tag(MeterNames.CACHE_TYPE, MeterNames.SNAPSHOT).gauge().value()).isEqualTo(7.0);
        double age = meters.find(MeterNames.CACHE_AGE).tag(MeterNames.CACHE, "test-snapshot").gauge().value();
        assertThat(age).isFinite().isGreaterThanOrEqualTo(0.0);
    }

    @Test
    void age_isNaN_whenFirstBuildFailed() {
        SnapshotCache<Count> cache = start(() -> {
            throw new IllegalStateException("down");
        });

        assertThat(cache.get().value()).isEqualTo(EMPTY_VALUE);
        assertThat(meters.find(MeterNames.CACHE_AGE).tag(MeterNames.CACHE, "test-snapshot").gauge().value()).isNaN();
    }

    @Test
    void invalidBuild_keepsOldValue_countsFailure_andWarns() {
        SnapshotCache<Count> cache = start(() -> builds.incrementAndGet() == 2 ? -2 : builds.get());

        events.publish(new Changed(1));

        assertThat(cache.get().value()).isEqualTo(1);
        assertThat(failed()).isEqualTo(1.0);
        double warned = meters.find(MeterNames.CHECK).tag(MeterNames.KIND, "state").tag(MeterNames.LEVEL, "warn")
                .tag(MeterNames.OUTCOME, MeterNames.VIOLATED).counters().stream()
                .filter(c -> c.getId().getTag(MeterNames.NAME).startsWith("SnapshotCacheTest.rebuild.candidate"))
                .mapToDouble(c -> c.count()).sum();
        assertThat(warned).isGreaterThanOrEqualTo(1.0);
    }

    @Test
    void invalidFirstBuild_keepsEmpty_andSchedulesRetry() {
        SnapshotCache<Count> cache = start(() -> -2);

        assertThat(cache.get()).isEqualTo(EMPTY);
        assertThat(cache.retryPending()).isTrue();
        assertThat(failed()).isEqualTo(1.0);
    }

    @Test
    void invalidEmpty_refusedAtStart() {
        assertThatThrownBy(() -> SnapshotCache.start(CacheName.of("test-snapshot"), SnapshotCacheTest.class,
                new Count(-5), () -> new Count(1), Count::value, events, List.of(Changed.class), LONG_DELAY))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void malformedName_refusedAtStart() {
        assertThatThrownBy(() -> SnapshotCache.start(CacheName.of("Tree_Of_Life"), SnapshotCacheTest.class,
                EMPTY, () -> new Count(1), Count::value, events, List.of(Changed.class), LONG_DELAY))
                .isInstanceOf(InvariantViolationException.class);
    }
}
