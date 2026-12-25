package com.naturalist.cache;

import com.fasterxml.jackson.annotation.JsonValue;
import com.naturalist.ddd.NamedValue;
import com.naturalist.observability.constraints.KebabFormatConstraint;
import java.util.function.Function;

/**
 * The kebab-case name of an in-memory cache. It is the {@code cache} tag of every cache meter. Like any named value it
 * holds what it is given, and whoever uses it asks whether it is valid: a cache refuses to start under a malformed name.
 */
public record CacheName(String value) implements NamedValue<String> {

    public static CacheName of(String value) {
        return new CacheName(value);
    }

    @Override
    @JsonValue
    public String value() {
        return value;
    }

    @Override
    public boolean isValid() {
        return new KebabFormatConstraint<>(value, Function.<String>identity(), "value").isValid();
    }

    @Override
    public String toString() {
        return String.valueOf(value);
    }
}
