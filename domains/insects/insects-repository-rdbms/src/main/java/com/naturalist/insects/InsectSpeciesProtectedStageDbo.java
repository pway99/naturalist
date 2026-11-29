package com.naturalist.insects;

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
 * Child row for one member of an {@link InsectSpeciesInfo}'s {@code ChemicalDefense.protectedStages}
 * {@code Set<LifeStageKind>}. Stored reference is the numeric {@code species_id} (FK-enforced); the
 * DBO carries the species's {@code name} for the mapper's JOIN projection (read) and nested-select
 * (write). {@link LifeStageKind} round-trips as its {@code name()} / {@code valueOf}.
 */
@DboSchema(table = "insect_species_protected_stage", primaryKey = "species_id,stage_kind",
        foreignKeys = @Fk(columns = "species_id", references = "insect_species(id)"),
        entity = InsectSpeciesInfo.class)
final class InsectSpeciesProtectedStageDbo implements Dbo {
    String speciesName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String stageKind;

    private static final Observer observer = Observer.forClass(InsectSpeciesProtectedStageDbo.class);

    static InsectSpeciesProtectedStageDbo from(InsectSpeciesName speciesName, LifeStageKind stage) {
        observer.arguments("from", i -> i
                .entityName(speciesName, "speciesName")
                .notNull(stage, "stage"))
                .throwWhenInvalid();
        InsectSpeciesProtectedStageDbo d = new InsectSpeciesProtectedStageDbo();
        d.speciesName = NamedValues.value(speciesName);
        d.stageKind = stage.name();
        return d;
    }

    LifeStageKind toStageKind() {
        observer.state("toStageKind", s -> s.observable(this, "row")).observe(Level.WARN);
        return Enums.named(LifeStageKind.class, stageKind);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(speciesName, "speciesName")
                .notBlank(stageKind, "stageKind")
                .maxLength(stageKind, 16, "stageKind")
                .enumValue(stageKind, LifeStageKind.class, "stageKind");
    }
}
