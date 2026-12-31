package com.naturalist.arachnids;

import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one member of a {@link ArachnidFamily}'s {@code Set<CommonName>}. Stored reference is
 * the numeric {@code family_id} (FK-enforced); the DBO carries the family's {@code name} for the
 * mapper's JOIN projection (read) and nested-select (write).
 */
@DboSchema(table = "arachnid_family_common_name", primaryKey = "family_id,label",
        foreignKeys = @Fk(columns = "family_id", references = "arachnid_family(id)"),
        entity = ArachnidFamily.class)
final class ArachnidFamilyCommonNameDbo implements Dbo {
    String familyName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String label;

    private static final Observer observer = Observer.forClass(ArachnidFamilyCommonNameDbo.class);

    static ArachnidFamilyCommonNameDbo from(ArachnidFamilyName familyName, CommonName commonName) {
        observer.arguments("from", i -> i
                .entityName(familyName, "familyName")
                .namedValue(commonName, "commonName"))
                .throwWhenInvalid();
        ArachnidFamilyCommonNameDbo d = new ArachnidFamilyCommonNameDbo();
        d.familyName = NamedValues.value(familyName);
        d.label = NamedValues.value(commonName);
        return d;
    }

    CommonName toCommonName() {
        observer.state("toCommonName", s -> s.observable(this, "row")).observe(Level.WARN);
        return CommonName.of(label);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(familyName, "familyName")
                .notBlank(label, "label")
                .maxLength(label, CommonName.MAX_LENGTH, "label");
    }
}
