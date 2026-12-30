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
 * Child row for one member of a {@link VertebrateGenus}'s {@code Set<CommonName>}. Stored reference is
 * the numeric {@code genus_id} (FK-enforced); the DBO carries the genus's {@code name} for the
 * mapper's JOIN projection (read) and nested-select (write). {@link CommonName}'s {@link Locale}
 * round-trips as its BCP-47 language tag.
 */
@DboSchema(table = "vertebrate_genus_common_name", primaryKey = "genus_id,label,locale",
        foreignKeys = @Fk(columns = "genus_id", references = "vertebrate_genus(id)"),
        entity = VertebrateGenus.class)
final class VertebrateGenusCommonNameDbo implements Dbo {
    String genusName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String label;
    String locale;

    private static final Observer observer = Observer.forClass(VertebrateGenusCommonNameDbo.class);

    static VertebrateGenusCommonNameDbo from(VertebrateGenusName genusName, CommonName commonName) {
        observer.arguments("from", i -> i
                .entityName(genusName, "genusName")
                .valueObject(commonName, "commonName"))
                .throwWhenInvalid();
        VertebrateGenusCommonNameDbo d = new VertebrateGenusCommonNameDbo();
        d.genusName = NamedValues.value(genusName);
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
                .kebabFormat(genusName, "genusName")
                .notBlank(label, "label")
                .maxLength(label, CommonName.MAX_LABEL_LENGTH, "label")
                .notBlank(locale, "locale")
                .maxLength(locale, CommonName.MAX_LOCALE_LENGTH, "locale");
    }
}
