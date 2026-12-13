package com.naturalist.cache;

import com.fasterxml.jackson.annotation.JsonValue;
import com.naturalist.observability.Observer;

/**
 * The kebab-case name of an in-memory cache. It is the {@code cache} tag of every cache meter, so
 * a malformed name is refused (observed, through {@code throwWhenInvalid}) where it is written.
 */
public record CacheName(@JsonValue String value) {
    public CacheName {
        observer.arguments("constructor", i -> i
                .kebabFormat(value, "value"))
                .throwWhenInvalid();
    }

    public static CacheName of(String value) {
        return new CacheName(value);
    }

    @Override
    public String toString() {
        return value;
    }

    private static final Observer observer = Observer.forClass(CacheName.class);
}
