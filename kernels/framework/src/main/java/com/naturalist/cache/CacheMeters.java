package com.naturalist.cache;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToDoubleFunction;
import com.naturalist.observability.Level;
import com.naturalist.observability.MeterNames;
import com.naturalist.observability.Observer;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Metrics;

/**
 * The meters of the named caches. A gauge holds its state weakly, so a dropped cache is not pinned
 * by its own meter; registering a second gauge under the same cache name replaces the first.
 */
final class CacheMeters {
    private static final Observer observer = Observer.forClass(CacheMeters.class);
    private static final ConcurrentHashMap<CacheName, Class<?>> OWNERS = new ConcurrentHashMap<>();

    private CacheMeters() {
    }

    static <S> void gauge(String meter, CacheName name, String type, Class<?> owner, S state, ToDoubleFunction<S> value) {
        Class<?> previous = OWNERS.put(name, owner);
        if (previous != null && !previous.equals(owner)) {
            observer.refused("gauge", "nameUnique").observe(Level.WARN);
        }
        Gauge existing = Metrics.globalRegistry.find(meter).tag(MeterNames.CACHE, name.value()).gauge();
        if (existing != null) {
            Metrics.globalRegistry.remove(existing);
        }
        Gauge.builder(meter, state, value)
                .tag(MeterNames.CACHE, name.value())
                .tag(MeterNames.CACHE_TYPE, type)
                .strongReference(false)
                .register(Metrics.globalRegistry);
    }

    static void build(CacheName name, boolean succeeded) {
        Counter.builder(MeterNames.CACHE_BUILDS)
                .tag(MeterNames.CACHE, name.value())
                .tag(MeterNames.OUTCOME, succeeded ? MeterNames.SUCCEEDED : MeterNames.FAILED)
                .register(Metrics.globalRegistry)
                .increment();
    }
}
