package com.naturalist.cache;

import java.util.function.Function;

/**
 * Creates {@link KeyedCache}s. The in-memory adapter ignores {@code keyForm} and {@code valueType}; an adapter over a
 * shared store needs them to write a key as text and read a value back.
 */
public interface KeyedCaches {

    /**
     * A new, empty cache that meters itself under {@code name}.
     *
     * @param owner the class that owns the cache, for the meter-name clash check
     * @param keyForm a key as the text a shared store files it under; stable across runs and distinct per key
     * @param valueType the type of a cached value, which must round-trip through Jackson
     */
    <K, V> KeyedCache<K, V> create(CacheName name, Class<?> owner, Function<? super K, String> keyForm,
                                   Class<V> valueType);
}
