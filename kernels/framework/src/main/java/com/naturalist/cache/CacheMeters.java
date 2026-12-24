package com.naturalist.cache;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToDoubleFunction;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.MeterNames;
import com.naturalist.observability.Metric;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

/**
 * The meters of the named caches. A gauge holds its state weakly, so a dropped cache is not pinned
 * by its own meter; registering a second gauge under the same cache name replaces the first.
 */
final class CacheMeters {
    private static final Observer observer = Observer.forClass(CacheMeters.class);
    private static final ConcurrentHashMap<CacheName, Class<?>> OWNERS = new ConcurrentHashMap<>();

    private CacheMeters() {
    }

    /**
     * Registers the gauge, replacing one the same owner registered before (a test graph rebuilds the same class). A
     * name another owner class already claimed is refused before anything is removed or registered: over a shared
     * store the two would share one key space. Synchronized: the owner check and the replace happen as one step.
     */
    static synchronized <S> void gauge(String meter, CacheName name, String type, Class<?> owner, S state,
                                       ToDoubleFunction<S> value) {
        MethodObserver methodObserver = observer.forMethod("gauge");
        methodObserver.arguments(i -> i
                .notBlank(meter, "meter")
                .namedValue(name, "name")
                .notBlank(type, "type")
                .notNull(owner, "owner")
                .notNull(state, "state")
                .notNull(value, "value")).throwWhenInvalid();
        Class<?> previous = OWNERS.get(name);
        methodObserver.state(s -> s.isTrue(previous == null || previous.equals(owner), "nameUnique"))
                .throwWhenInvalid();
        OWNERS.put(name, owner);
        Metric.gauge(meter)
                .tag(MeterNames.CACHE, NamedValues.value(name))
                .tag(MeterNames.CACHE_TYPE, type)
                .replaceGauge(state, value);
    }

    /** Registers both build outcome counters at zero, so the first build of either outcome is a visible increase. */
    static void builds(CacheName name) {
        observer.arguments("builds", i -> i.namedValue(name, "name")).throwWhenInvalid();
        buildCounter(name, MeterNames.SUCCEEDED).registerCounter();
        buildCounter(name, MeterNames.FAILED).registerCounter();
    }

    static void build(CacheName name, Boolean succeeded) {
        observer.arguments("build", i -> i
                .namedValue(name, "name")
                .notNull(succeeded, "succeeded")).throwWhenInvalid();
        buildCounter(name, succeeded ? MeterNames.SUCCEEDED : MeterNames.FAILED).incrementCounter();
    }

    private static Metric buildCounter(CacheName name, String outcome) {
        return Metric.counter(MeterNames.CACHE_BUILDS)
                .tag(MeterNames.CACHE, NamedValues.value(name))
                .tag(MeterNames.OUTCOME, outcome);
    }
}
