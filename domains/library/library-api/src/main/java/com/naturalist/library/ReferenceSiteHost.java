package com.naturalist.library;

import com.fasterxml.jackson.annotation.JsonValue;
import com.naturalist.ddd.NamedValue;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The host name of a reference site, such as {@code eol.org}: lower case, at least two labels, no scheme, port or path.
 * An IP address is not one, since its last label is a number. The constructor never throws, so a malformed host the
 * administrator typed can be counted and answered.
 */
public record ReferenceSiteHost(String value) implements NamedValue<String> {

    /** The longest host name DNS allows. */
    public static final int MAX_LENGTH = 253;

    private static final Pattern HOST =
            Pattern.compile("(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z](?:[a-z0-9-]{0,61}[a-z0-9])");

    /** The host for {@code value}, stripped and in lower case; null stays null. */
    public static ReferenceSiteHost of(String value) {
        return new ReferenceSiteHost(value == null ? null : value.strip().toLowerCase(Locale.ROOT));
    }

    @Override
    @JsonValue
    public String value() {
        return value;
    }

    @Override
    public boolean isValid() {
        return value != null && value.length() <= MAX_LENGTH && HOST.matcher(value).matches();
    }

    /** Whether {@code host}, in lower case, is this host or one under it ({@code en.wikipedia.org}); no host is neither. */
    boolean covers(@Nullable String host) {
        return host != null && (host.equals(value) || host.endsWith("." + value));
    }
}
