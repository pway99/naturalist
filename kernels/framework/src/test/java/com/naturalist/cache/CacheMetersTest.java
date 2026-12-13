package com.naturalist.cache;

import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicInteger;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.MeterNames;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CacheMetersTest {

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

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

    @Test
    void gauge_reportsStateValue() {
        AtomicInteger held = new AtomicInteger(3);
        CacheMeters.gauge(MeterNames.CACHE_ENTRIES, CacheName.of("test-cache"), MeterNames.KEYED, CacheMetersTest.class,
                held, AtomicInteger::doubleValue);

        assertThat(meters.find(MeterNames.CACHE_ENTRIES).tag(MeterNames.CACHE, "test-cache")
                .tag(MeterNames.CACHE_TYPE, MeterNames.KEYED).gauge().value()).isEqualTo(3.0);
    }

    @Test
    void gauge_sameName_reportsNewestInstance() {
        AtomicInteger first = new AtomicInteger(1);
        AtomicInteger second = new AtomicInteger(2);
        CacheName name = CacheName.of("newest-cache");
        CacheMeters.gauge(MeterNames.CACHE_ENTRIES, name, MeterNames.KEYED, CacheMetersTest.class, first, AtomicInteger::doubleValue);
        CacheMeters.gauge(MeterNames.CACHE_ENTRIES, name, MeterNames.KEYED, CacheMetersTest.class, second, AtomicInteger::doubleValue);

        assertThat(meters.find(MeterNames.CACHE_ENTRIES).tag(MeterNames.CACHE, "newest-cache").gauges()).hasSize(1);
        assertThat(meters.find(MeterNames.CACHE_ENTRIES).tag(MeterNames.CACHE, "newest-cache").gauge().value()).isEqualTo(2.0);
    }

    @Test
    void gauge_doesNotPinState() throws InterruptedException {
        Object state = new Object();
        WeakReference<Object> reference = new WeakReference<>(state);
        CacheMeters.gauge(MeterNames.CACHE_ENTRIES, CacheName.of("weak-cache"), MeterNames.SNAPSHOT, CacheMetersTest.class,
                state, s -> 1.0);
        state = null;

        for (int attempt = 0; attempt < 50 && reference.get() != null; attempt++) {
            System.gc();
            Thread.sleep(20);
        }

        assertThat(reference.get()).isNull();
    }

    @Test
    void gauge_sameNameOtherOwner_refused_firstGaugeUntouched() {
        CacheName name = CacheName.of("owner-clash-cache");
        AtomicInteger a = new AtomicInteger(1);
        AtomicInteger b = new AtomicInteger(2);
        CacheMeters.gauge(MeterNames.CACHE_ENTRIES, name, MeterNames.KEYED, CacheMetersTest.class, a, AtomicInteger::doubleValue);

        assertThatThrownBy(() -> CacheMeters.gauge(MeterNames.CACHE_ENTRIES, name, MeterNames.KEYED, CacheMeters.class,
                b, AtomicInteger::doubleValue)).isInstanceOf(InvariantViolationException.class);

        assertThat(meters.find(MeterNames.CACHE_ENTRIES).tag(MeterNames.CACHE, "owner-clash-cache").gauges()).hasSize(1);
        assertThat(meters.find(MeterNames.CACHE_ENTRIES).tag(MeterNames.CACHE, "owner-clash-cache").gauge().value())
                .isEqualTo(1.0);
        double violations = meters.find(MeterNames.CHECK).tag(MeterNames.OUTCOME, MeterNames.VIOLATED)
                .counters().stream()
                .filter(c -> c.getId().getTag(MeterNames.NAME).endsWith("nameUnique"))
                .filter(c -> c.getId().getTag(MeterNames.NAME).startsWith("CacheMeters.gauge"))
                .mapToDouble(c -> c.count()).sum();
        assertThat(violations).isEqualTo(1.0);
    }

    @Test
    void builds_registersBothOutcomesAtZero() {
        CacheName name = CacheName.of("zero-cache");
        CacheMeters.builds(name);

        assertThat(meters.find(MeterNames.CACHE_BUILDS).tag(MeterNames.CACHE, "zero-cache")
                .tag(MeterNames.OUTCOME, MeterNames.FAILED).counter().count()).isZero();
        assertThat(meters.find(MeterNames.CACHE_BUILDS).tag(MeterNames.CACHE, "zero-cache")
                .tag(MeterNames.OUTCOME, MeterNames.SUCCEEDED).counter().count()).isZero();
    }

    @Test
    void build_nullOutcome_refused() {
        assertThatThrownBy(() -> CacheMeters.build(CacheName.of("build-cache"), null))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void build_countsOutcome() {
        CacheName name = CacheName.of("build-cache");
        CacheMeters.build(name, false);
        CacheMeters.build(name, false);

        assertThat(meters.find(MeterNames.CACHE_BUILDS).tag(MeterNames.CACHE, "build-cache")
                .tag(MeterNames.OUTCOME, MeterNames.FAILED).counter().count()).isEqualTo(2.0);
    }
}
