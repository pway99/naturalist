package com.naturalist.plants.phytochemistry;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one member of a constituent's {@code Set<PlantTissue>}. The stored reference is
 * the numeric {@code constituent_id} (FK-enforced); the DBO carries the constituent's {@code name}
 * for the mapper's JOIN projection (read) and nested-select (write). {@link PlantTissue} is an
 * enum persisted by its constant name.
 */
@DboSchema(table = "phytochemical_constituent_tissue", primaryKey = "constituent_id,tissue",
        foreignKeys = @Fk(columns = "constituent_id", references = "phytochemical_constituent(id)"),
        entity = PhytochemicalConstituent.class)
final class PhytochemicalConstituentTissueDbo implements Dbo {
    String constituentName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String tissue;

    private static final Observer observer = Observer.forClass(PhytochemicalConstituentTissueDbo.class);

    static PhytochemicalConstituentTissueDbo from(PhytochemicalConstituentName constituentName, PlantTissue tissue) {
        observer.arguments("from", i -> i
                .entityName(constituentName, "constituentName")
                .notNull(tissue, "tissue"))
                .throwWhenInvalid();
        PhytochemicalConstituentTissueDbo d = new PhytochemicalConstituentTissueDbo();
        d.constituentName = NamedValues.value(constituentName);
        d.tissue = tissue.name();
        return d;
    }

    PlantTissue toTissue() {
        observer.state("toTissue", s -> s.observable(this, "row")).observe(Level.WARN);
        return Enums.named(PlantTissue.class, tissue);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(constituentName, "constituentName")
                .notBlank(tissue, "tissue")
                .maxLength(tissue, 32, "tissue")
                .enumValue(tissue, PlantTissue.class, "tissue");
    }
}
