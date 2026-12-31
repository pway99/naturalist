package com.naturalist.catalog;

import com.fasterxml.jackson.annotation.JsonValue;
import com.naturalist.ddd.NamedValue;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.ScientificName;
import org.apache.commons.lang3.StringUtils;

import java.util.Set;

/**
 * What a reader is shown an entity as: {@code Pipevine swallowtail}. An organism is called by its common name, or by its
 * scientific name when it has none; anything else by whatever name its domain gives it. It is for reading, never for
 * finding: an {@link EntityRef} does that.
 */
public record DisplayName(String value) implements NamedValue<String> {

    private static final Observer observer = Observer.forClass(DisplayName.class);

    public static DisplayName of(String value) {
        return new DisplayName(value);
    }

    /** The organism's {@link CommonName#first first common name}, or its scientific name when it has none. */
    public static DisplayName ofOrganism(Set<CommonName> commonNames, ScientificName scientificName) {
        observer.arguments("ofOrganism", i -> i
                .notNull(commonNames, "commonNames")
                .namedValue(scientificName, "scientificName"))
                .throwWhenInvalid();
        return of(CommonName.first(commonNames).map(NamedValues::value).orElseGet(() -> NamedValues.value(scientificName)));
    }

    /** A slug read as words, for an entity no domain describes: {@code honey-bee} is shown as {@code Honey bee}. */
    public static DisplayName ofSlug(String slug) {
        observer.arguments("ofSlug", i -> i.notNull(slug, "slug")).throwWhenInvalid();
        return of(StringUtils.capitalize(slug.replace('-', ' ')));
    }

    @Override
    @JsonValue
    public String value() {
        return value;
    }

    @Override
    public boolean isValid() {
        return StringUtils.isNotBlank(value);
    }
}
