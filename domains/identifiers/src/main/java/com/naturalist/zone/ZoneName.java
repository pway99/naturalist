package com.naturalist.zone;

import com.fasterxml.jackson.annotation.JsonValue;
import com.naturalist.ddd.NamedValue;

/**
 * The title a naturalist gives a zone, as pages show it: free text such as {@code "Front Yard Meadow"}
 * or {@code "Box 1"}, spaces and capitals allowed. It is not the zone's identity ({@link ZoneId}) and
 * makes no uniqueness claim. A {@link NamedValue}{@code <String>} whose constructor never throws, so
 * the owning record's {@code invariants()} counts a blank or over-long title.
 *
 * <p>{@code @JsonValue} on {@link #value()} serialises as a plain string.
 */
public record ZoneName(String value) implements NamedValue<String> {

    private static final int MAX_LENGTH = 64;

    /** The title for {@code value}, stripped of surrounding whitespace; null stays null. */
    public static ZoneName of(String value) {
        return new ZoneName(value == null ? null : value.strip());
    }

    @Override
    @JsonValue
    public String value() {
        return value;
    }

    @Override
    public boolean isValid() {
        return value != null && !value.isBlank() && value.length() <= MAX_LENGTH;
    }
}
