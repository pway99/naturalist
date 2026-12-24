package com.naturalist.cache;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import com.naturalist.observability.MeterNames;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

/** {@link KeyedCaches} over a {@link ConcurrentHashMap} per cache; nothing survives the process. */
public final class InMemoryKeyedCaches implements KeyedCaches {

    private static final Observer observer = Observer.forClass(InMemoryKeyedCaches.class);

    public InMemoryKeyedCaches() {
    }

    @Override
    public <K, V> KeyedCache<K, V> create(CacheName name, Class<?> owner, Function<? super K, String> keyForm,
                                          Class<V> valueType) {
        observer.arguments("create", i -> i
                .namedValue(name, "name")
                .notNull(owner, "owner")
                .notNull(keyForm, "keyForm")
                .notNull(valueType, "valueType")).throwWhenInvalid();
        InMemoryKeyedCache<K, V> cache = new InMemoryKeyedCache<>(name);
        CacheMeters.gauge(MeterNames.CACHE_ENTRIES, name, MeterNames.KEYED, owner, cache, InMemoryKeyedCache::size);
        return cache;
    }

    private static final class InMemoryKeyedCache<K, V> implements KeyedCache<K, V> {

        private final CacheName name;
        private final ConcurrentHashMap<K, V> entries = new ConcurrentHashMap<>();

        private InMemoryKeyedCache(CacheName name) {
            this.name = name;
        }

        @Override
        public CacheName name() {
            return name;
        }

        @Override
        public Optional<V> get(K key, Function<? super K, Optional<V>> load) {
            MethodObserver methodObserver = observer.forMethod("get");
            methodObserver.arguments(i -> i
                    .notNull(key, "key")
                    .notNull(load, "load")).throwWhenInvalid();
            V cached = entries.get(key);
            if (cached != null) {
                return Optional.of(cached);
            }
            // loaded outside the map's bin lock: a loader may be slow
            Optional<V> loaded = load.apply(key);
            methodObserver.state(s -> s.notNull(loaded, "loaded")).throwWhenInvalid();
            if (loaded.isEmpty()) {
                return loaded;
            }
            V winner = entries.putIfAbsent(key, loaded.get());
            return Optional.of(winner != null ? winner : loaded.get());
        }

        @Override
        public void remove(K key) {
            observer.arguments("remove", i -> i.notNull(key, "key")).throwWhenInvalid();
            entries.remove(key);
        }

        @Override
        public void clear() {
            entries.clear();
        }

        @Override
        public int size() {
            return entries.size();
        }
    }
}
