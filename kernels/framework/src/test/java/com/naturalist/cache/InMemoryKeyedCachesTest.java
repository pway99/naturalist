package com.naturalist.cache;

import java.util.Optional;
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

class InMemoryKeyedCachesTest {

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final AtomicInteger loads = new AtomicInteger();
    private KeyedCache<String, String> cache;

    @BeforeEach
    void bindMeters() {
        Metrics.addRegistry(meters);
        cache = new InMemoryKeyedCaches().create(CacheName.of("test-keyed"), InMemoryKeyedCachesTest.class,
                key -> key, String.class);
    }

    @AfterEach
    void unbindMeters() {
        // The global registry outlives the test; leave no cache meter behind for other tests' registries to replay.
        Metrics.globalRegistry.getMeters().stream()
                .filter(m -> m.getId().getName().startsWith("naturalist.cache."))
                .forEach(Metrics.globalRegistry::remove);
        Metrics.removeRegistry(meters);
    }

    private Optional<String> load(String key) {
        loads.incrementAndGet();
        return Optional.of(key + "-value");
    }

    @Test
    void get_absent_loadsAndStores() {
        assertThat(cache.get("a", this::load)).contains("a-value");
        assertThat(cache.get("a", this::load)).contains("a-value");

        assertThat(loads).hasValue(1);
    }

    @Test
    void get_emptyLoad_storesNothing_nextCallLoadsAgain() {
        assertThat(cache.get("a", key -> {
            loads.incrementAndGet();
            return Optional.empty();
        })).isEmpty();
        assertThat(cache.size()).isZero();

        assertThat(cache.get("a", this::load)).contains("a-value");
        assertThat(loads).hasValue(2);
    }

    @Test
    void get_throwingLoad_propagates_storesNothing() {
        assertThatThrownBy(() -> cache.get("a", key -> {
            throw new IllegalStateException("down");
        })).isInstanceOf(IllegalStateException.class).hasMessage("down");
        assertThat(cache.size()).isZero();

        assertThat(cache.get("a", this::load)).contains("a-value");
    }

    @Test
    void remove_and_clear() {
        cache.get("a", this::load);
        cache.get("b", this::load);

        cache.remove("a");

        assertThat(cache.size()).isEqualTo(1);
        cache.get("a", this::load);
        assertThat(loads).hasValue(3);

        cache.clear();

        assertThat(cache.size()).isZero();
    }

    @Test
    void size_andEntriesGauge() {
        cache.get("a", this::load);
        cache.get("b", this::load);

        assertThat(cache.size()).isEqualTo(2);
        assertThat(cache.name()).isEqualTo(CacheName.of("test-keyed"));
        assertThat(meters.find(MeterNames.CACHE_ENTRIES).tag(MeterNames.CACHE, "test-keyed")
                .tag(MeterNames.CACHE_TYPE, MeterNames.KEYED).gauge().value()).isEqualTo(2.0);
    }

    @Test
    void get_nullKey_throws() {
        assertThatThrownBy(() -> cache.get(null, this::load)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> cache.get("a", null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void get_loaderAnswersNull_refusedAndCounted_storesNothing() {
        assertThatThrownBy(() -> cache.get("a", key -> null)).isInstanceOf(InvariantViolationException.class);

        assertThat(cache.size()).isZero();
        double violations = meters.find(MeterNames.CHECK).tag(MeterNames.OUTCOME, MeterNames.VIOLATED)
                .tag(MeterNames.NAME, "InMemoryKeyedCaches.get.loaded").counters().stream()
                .mapToDouble(c -> c.count()).sum();
        assertThat(violations).isEqualTo(1.0);
    }

    @Test
    void create_nullArgument_throws() {
        assertThatThrownBy(() -> new InMemoryKeyedCaches().create(null, InMemoryKeyedCachesTest.class,
                key -> "k", String.class)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void create_malformedName_throws() {
        assertThatThrownBy(() -> new InMemoryKeyedCaches().create(CacheName.of("Tree_Of_Life"),
                InMemoryKeyedCachesTest.class, (String key) -> key, String.class))
                .isInstanceOf(InvariantViolationException.class);
    }
}
