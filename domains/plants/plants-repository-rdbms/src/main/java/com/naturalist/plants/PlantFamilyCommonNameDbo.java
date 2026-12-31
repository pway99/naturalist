package com.naturalist.plants;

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
 * Child row for one member of a {@link PlantFamily}'s {@code Set<CommonName>}. Stored reference is
 * the numeric {@code family_id} (FK-enforced); the DBO carries the family's {@code name} for the
 * mapper's JOIN projection (read) and nested-select (write).
 */
@DboSchema(table = "plant_family_common_name", primaryKey = "family_id,label",
        foreignKeys = @Fk(columns = "family_id", references = "plant_family(id)"),
        entity = PlantFamily.class)
final class PlantFamilyCommonNameDbo implements Dbo {
    String familyName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String label;

    private static final Observer observer = Observer.forClass(PlantFamilyCommonNameDbo.class);

    static PlantFamilyCommonNameDbo from(PlantFamilyName familyName, CommonName commonName) {
        observer.arguments("from", i -> i
                .entityName(familyName, "familyName")
                .namedValue(commonName, "commonName"))
                .throwWhenInvalid();
        PlantFamilyCommonNameDbo d = new PlantFamilyCommonNameDbo();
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
