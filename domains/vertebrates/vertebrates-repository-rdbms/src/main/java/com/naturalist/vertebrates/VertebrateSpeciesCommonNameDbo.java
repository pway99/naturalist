package com.naturalist.vertebrates;

import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Child row for one member of a {@link VertebrateSpecies}'s {@code Set<CommonName>}. Stored reference is
 * the numeric {@code species_id} (FK-enforced); the DBO carries the species's {@code name} for the
 * mapper's JOIN projection (read) and nested-select (write). {@link CommonName}'s {@link Locale}
 * round-trips as its BCP-47 language tag.
 */
@DboSchema(table = "vertebrate_species_common_name", primaryKey = "species_id,label,locale",
        foreignKeys = @Fk(columns = "species_id", references = "vertebrate_species(id)"),
        entity = VertebrateSpecies.class)
final class VertebrateSpeciesCommonNameDbo implements Dbo {
    String speciesName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String label;
    String locale;

    private static final Observer observer = Observer.forClass(VertebrateSpeciesCommonNameDbo.class);

    static VertebrateSpeciesCommonNameDbo from(VertebrateSpeciesName speciesName, CommonName commonName) {
        observer.arguments("from", i -> i
                .entityName(speciesName, "speciesName")
                .valueObject(commonName, "commonName"))
                .throwWhenInvalid();
        VertebrateSpeciesCommonNameDbo d = new VertebrateSpeciesCommonNameDbo();
        d.speciesName = NamedValues.value(speciesName);
        d.label = commonName.label();
        d.locale = commonName.locale().toLanguageTag();
        return d;
    }

    CommonName toCommonName() {
        observer.state("toCommonName", s -> s.observable(this, "row")).observe(Level.WARN);
        return CommonName.of(label, locale == null ? null : Locale.forLanguageTag(locale));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(speciesName, "speciesName")
                .notBlank(label, "label")
                .maxLength(label, CommonName.MAX_LABEL_LENGTH, "label")
                .notBlank(locale, "locale")
                .maxLength(locale, CommonName.MAX_LOCALE_LENGTH, "locale");
    }
}
