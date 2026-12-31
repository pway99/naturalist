package com.naturalist.fieldnotes;

import com.fasterxml.jackson.annotation.JsonValue;
import com.naturalist.ddd.NamedValue;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;

import java.util.Comparator;
import java.util.Optional;
import java.util.Set;

/**
 * An everyday name for a catalogue entity: "pipevine swallowtail", "California Dutchman's pipe". Common names are free
 * text, often regional and often ambiguous, so one is never an identity: the entity that owns the name carries it in a
 * {@code Set<CommonName>} beside its scientific name, and the catalogue search finds the entity by any of them.
 */
public record CommonName(String value) implements NamedValue<String> {

    private static final Observer observer = Observer.forClass(CommonName.class);

    /** The longest name the store holds (the {@code *_common_name.label} columns). */
    public static final Integer MAX_LENGTH = 128;

    public static CommonName of(String value) {
        return new CommonName(value);
    }

    /**
     * The alphabetically first of {@code commonNames}, so the answer does not depend on set order. Empty when there is
     * none, and the entity is then called by its scientific name.
     */
    public static Optional<CommonName> first(Set<CommonName> commonNames) {
        return observer.validArguments("first", commonNames, "commonNames", Level.WARN,
                (i, commonName) -> i.namedValue(commonName, "commonName"))
                .min(Comparator.comparing(CommonName::value,
                        String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder())));
    }

    @Override
    @JsonValue
    public String value() {
        return value;
    }

    @Override
    public boolean isValid() {
        return StringUtils.isNotBlank(value) && value.length() <= MAX_LENGTH;
    }
}
