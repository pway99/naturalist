package com.naturalist.ddd;

import com.fasterxml.jackson.annotation.JsonValue;
import com.naturalist.observability.constraints.WebAddressFormatConstraint;

import java.util.function.Function;

/**
 * A typed absolute web address ({@code http} or {@code https}), such as the deep link an
 * {@code AuthorityReference} carries into an external catalogue. A {@link NamedValue}{@code <String>}
 * on the {@link EmailAddress} pattern: the constructor never throws, so a malformed address read
 * from storage or offered by a model can exist, be handed on, and be counted by the owning
 * record's {@code invariants()} through {@code Constraints#webAddress}. That replaces parsing a
 * {@code java.net.URI} at every reader, whose syntax exception each reader had to catch.
 *
 * <p>{@link #isValid()} delegates to {@link WebAddressFormatConstraint}, the same check
 * {@code Constraints#webAddress} observes, so both agree and the metric tag reads
 * {@code constraint=WebAddressFormatConstraint}.
 *
 * <p>{@code @JsonValue} on {@link #value()} serialises as a plain string and the
 * {@code NamedValue} supertype reads one back, so JSON carries {@code "url": "https://..."}.
 */
public record WebAddress(String value) implements NamedValue<String> {

    /** The address for {@code value}, stripped of surrounding whitespace; null stays null. */
    public static WebAddress of(String value) {
        return new WebAddress(value == null ? null : value.strip());
    }

    @Override
    @JsonValue
    public String value() {
        return value;
    }

    @Override
    public boolean isValid() {
        return new WebAddressFormatConstraint<>(value, Function.<String>identity(), "value").isValid();
    }
}
