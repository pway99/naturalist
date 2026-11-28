package com.naturalist.plants;

import org.jspecify.annotations.Nullable;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Parses a uuid column the Dbos read as text. A lookup from a string returns null instead of
 * throwing (C1): {@link UUID#fromString(String)} throws on malformed stored text, which would fail
 * the read with an exception that names neither the operation nor the row. The Dbo's row
 * observation counts the bad column; the consumer decides on the invalid id.
 */
final class StoredUuids {

    private static final Pattern UUID_TEXT =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private StoredUuids() {
    }

    /** The uuid {@code text} spells, or null when it is null, blank or not a uuid. Never throws. */
    static @Nullable UUID parseOrNull(@Nullable String text) {
        if (text == null || !UUID_TEXT.matcher(text).matches()) return null;
        return UUID.fromString(text);
    }
}
