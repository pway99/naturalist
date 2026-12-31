package com.naturalist.taxonomy;

import com.fasterxml.jackson.annotation.JsonValue;
import com.naturalist.ddd.NamedValue;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;

/**
 * The name science gives an entity, without its author: a species' two-part name ({@code Battus philenor}), or the name of
 * a genus or a higher rank ({@code Papilionidae}). It may come from the catalogue, from EOL or from a model's answer, so it
 * only has to say something; the parts the catalogue keeps, such as {@link TaxonomicGenus}, hold their own stricter rules.
 */
public record ScientificName(String value) implements NamedValue<String> {

    private static final Observer observer = Observer.forClass(ScientificName.class);

    public static ScientificName of(String value) {
        return new ScientificName(value);
    }

    /** The two-part name of the species {@code epithet} of {@code genus}. */
    public static ScientificName ofSpecies(TaxonomicGenus genus, TaxonomicSpecies epithet) {
        observer.arguments("ofSpecies", i -> i
                .namedValue(genus, "genus")
                .namedValue(epithet, "epithet"))
                .throwWhenInvalid();
        return of(NamedValues.value(genus) + " " + NamedValues.value(epithet));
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
