package com.naturalist.observability.constraints;

import com.naturalist.observability.Constraint;

import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Asserts that a string-typed value is a plausibly well-formed absolute web address: an
 * {@code http} or {@code https} scheme, a non-empty host, no whitespace anywhere, and no longer
 * than {@value #MAX_LENGTH} characters. A format check, like {@code enumValue}: it matches the
 * text and parses nothing, so it has no exception to catch.
 */
public record WebAddressFormatConstraint<T>(
        T o,
        Function<T, String> valueFunction,
        String name
) implements Constraint<String> {

    /** The de facto ceiling browsers and servers agree on. */
    static final int MAX_LENGTH = 2048;

    private static final Pattern WEB_ADDRESS = Pattern.compile("^https?://[^\\s/?#@]+(?:[/?#]\\S*)?$");

    @Override
    public String value() {
        return o == null ? null : valueFunction.apply(o);
    }

    @Override
    public boolean isValid() {
        String v = value();
        return v != null && v.length() <= MAX_LENGTH && WEB_ADDRESS.matcher(v).matches();
    }

    @Override
    public WebAddressFormatConstraint<T> withName(String name) {
        return new WebAddressFormatConstraint<>(o, valueFunction, name);
    }

    @Override
    public String errorMessage() {
        if (o == null) return "null carrier";
        String v = valueFunction.apply(o);
        if (v == null) return "null value";
        if (v.isEmpty()) return "empty value";
        if (v.length() > MAX_LENGTH) {
            return "Length %d exceeds max %d".formatted(v.length(), MAX_LENGTH);
        }
        return "Value '%s' is not an absolute http(s) address".formatted(v);
    }
}
