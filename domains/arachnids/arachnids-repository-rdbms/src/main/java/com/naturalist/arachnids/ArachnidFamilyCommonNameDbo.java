package com.naturalist.arachnids;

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
 * Child row for one member of a {@link ArachnidFamily}'s {@code Set<CommonName>}. Stored reference is
 * the numeric {@code family_id} (FK-enforced); the DBO carries the family's {@code name} for the
 * mapper's JOIN projection (read) and nested-select (write). {@link CommonName}'s {@link Locale}
 * round-trips as its BCP-47 language tag.
 */
@DboSchema(table = "arachnid_family_common_name", primaryKey = "family_id,label,locale",
        foreignKeys = @Fk(columns = "family_id", references = "arachnid_family(id)"),
        entity = ArachnidFamily.class)
final class ArachnidFamilyCommonNameDbo implements Dbo {
    String familyName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String label;
    String locale;

    private static final Observer observer = Observer.forClass(ArachnidFamilyCommonNameDbo.class);

    static ArachnidFamilyCommonNameDbo from(ArachnidFamilyName familyName, CommonName commonName) {
        observer.arguments("from", i -> i
                .entityName(familyName, "familyName")
                .valueObject(commonName, "commonName"))
                .throwWhenInvalid();
        ArachnidFamilyCommonNameDbo d = new ArachnidFamilyCommonNameDbo();
        d.familyName = NamedValues.value(familyName);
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
                .kebabFormat(familyName, "familyName")
                .notBlank(label, "label")
                .maxLength(label, CommonName.MAX_LABEL_LENGTH, "label")
                .notBlank(locale, "locale")
                .maxLength(locale, CommonName.MAX_LOCALE_LENGTH, "locale");
    }
}
