package com.naturalist.cache;

import java.util.regex.Pattern;
import com.fasterxml.jackson.annotation.JsonValue;
import com.naturalist.observability.Observer;

/**
 * The kebab-case name of an in-memory cache. It is the {@code cache} tag of every cache meter, so
 * a malformed name is refused (observed, through {@code throwWhenInvalid}) where it is written.
 */
public record CacheName(@JsonValue String value) {
    private static final Pattern KEBAB_CASE = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");

    public CacheName {
        observer.arguments("constructor", i -> i
                .isTrue(value != null && KEBAB_CASE.matcher(value).matches(), "kebabCase"))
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
