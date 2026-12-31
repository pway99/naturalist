package com.naturalist.insects;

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
 * Child row for one member of an {@link InsectSpeciesInfo}'s {@code Set<CommonName>}. Stored reference is
 * the numeric {@code species_id} (FK-enforced); the DBO carries the species's {@code name} for the
 * mapper's JOIN projection (read) and nested-select (write).
 */
@DboSchema(table = "insect_species_common_name", primaryKey = "species_id,label",
        foreignKeys = @Fk(columns = "species_id", references = "insect_species(id)"),
        entity = InsectSpeciesInfo.class)
final class InsectSpeciesCommonNameDbo implements Dbo {
    String speciesName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String label;

    private static final Observer observer = Observer.forClass(InsectSpeciesCommonNameDbo.class);

    static InsectSpeciesCommonNameDbo from(InsectSpeciesName speciesName, CommonName commonName) {
        observer.arguments("from", i -> i
                .entityName(speciesName, "speciesName")
                .namedValue(commonName, "commonName"))
                .throwWhenInvalid();
        InsectSpeciesCommonNameDbo d = new InsectSpeciesCommonNameDbo();
        d.speciesName = NamedValues.value(speciesName);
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
                .kebabFormat(speciesName, "speciesName")
                .notBlank(label, "label")
                .maxLength(label, CommonName.MAX_LENGTH, "label");
    }
}
