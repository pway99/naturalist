package com.naturalist.catalog;

import com.fasterxml.jackson.annotation.JsonValue;
import com.naturalist.ddd.NamedValue;
import org.apache.commons.lang3.StringUtils;

import java.util.regex.Pattern;

/**
 * The entry a reader asks to centre on, as a URL names it: {@code <domain>/<slug>}, both parts kebab-case. It is what an
 * entry is called before its domain has been asked for it; the domain answers with an {@link EntityRef}. Like any named
 * value it holds what it is given, and whoever uses it asks whether it is valid.
 */
public record GraphFocus(String value) implements NamedValue<String> {

    /** The longest focus that is read; anything longer is not valid. */
    public static final int MAX_LENGTH = 200;

    private static final Pattern SHAPE = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*/[a-z0-9]+(-[a-z0-9]+)*");

    /** Where the home page starts when no focus, or no resolvable one, is asked for. */
    public static final GraphFocus DEFAULT = GraphFocus.of("insects/battus-philenor");

    public static GraphFocus of(String value) {
        return new GraphFocus(value);
    }

    @Override
    @JsonValue
    public String value() {
        return value;
    }

    /** The slug of the domain that owns the entry: {@code insects}. */
    public String domain() {
        return StringUtils.substringBefore(value, "/");
    }

    /** The entry's own slug: {@code battus-philenor}. */
    public String slug() {
        return StringUtils.substringAfter(value, "/");
    }

    @Override
    public boolean isValid() {
        return value != null && value.length() <= MAX_LENGTH && SHAPE.matcher(value).matches();
    }

    @Override
    public String toString() {
        return String.valueOf(value);
    }
}
