package com.naturalist.cache;

import java.util.Optional;
import java.util.function.Function;

/**
 * A cache of values by key, filled on demand. The in-memory adapter is the first; an adapter over a shared store
 * implements the same contract, so a value must round-trip through Jackson to be cached.
 * <p>
 * A cache never answers a stale or wrong value: a value is stored only when {@code load} produced it, and an entry
 * is dropped only by {@link #remove} or {@link #clear}.
 *
 * @param <K> the key
 * @param <V> the cached value
 */
public interface KeyedCache<K, V> {

    /** The name the cache meters itself under. */
    CacheName name();

    /**
     * The value cached for {@code key}; when there is none, calls {@code load} and stores a present result.
     * An empty result stores nothing, so the next call loads again. A {@code load} that throws propagates the
     * exception and stores nothing. {@code load} runs without any lock held, so two threads that miss together may
     * both load; the value stored first is the one both answer.
     *
     * @param key the key; never null
     * @param load produces the value for a key that is not cached; never null
     */
    Optional<V> get(K key, Function<? super K, Optional<V>> load);

    /** Drops the entry for {@code key}, if any. */
    void remove(K key);

    /** Drops every entry. */
    void clear();

    /** How many entries the cache holds. */
    int size();
}
