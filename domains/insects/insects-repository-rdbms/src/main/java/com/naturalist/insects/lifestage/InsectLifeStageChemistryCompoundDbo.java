package com.naturalist.insects.lifestage;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/** Ordered child row: one {@code CompoundName} slug (cross-domain, no FK). Carries the life stage NAME. */
@DboSchema(table = "insect_life_stage_chemistry_compound", primaryKey = "life_stage_id,ordinal",
        foreignKeys = @Fk(columns = "life_stage_id", references = "insect_life_stage(id)"),
        entity = LifeStage.class)
final class InsectLifeStageChemistryCompoundDbo implements Dbo {
    String lifeStageName;
    Integer ordinal;
    String compoundName;

    private static final Observer observer = Observer.forClass(InsectLifeStageChemistryCompoundDbo.class);

    static InsectLifeStageChemistryCompoundDbo from(String lifeStageName, Integer ordinal, CompoundName compound) {
        observer.arguments("from", i -> i
                .kebabFormat(lifeStageName, "lifeStageName")
                .atLeast(ordinal, 0, "ordinal")
                .entityName(compound, "compound"))
                .throwWhenInvalid();
        InsectLifeStageChemistryCompoundDbo d = new InsectLifeStageChemistryCompoundDbo();
        d.lifeStageName = lifeStageName;
        d.ordinal = ordinal;
        d.compoundName = NamedValues.value(compound);
        return d;
    }

    CompoundName toName() {
        observer.state("toName", s -> s.observable(this, "row")).observe(Level.WARN);
        return CompoundName.of(compoundName);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(lifeStageName, "lifeStageName")
                .atLeast(ordinal, 0, "ordinal")
                .kebabFormat(compoundName, "compoundName")
                .maxLength(compoundName, CompoundName.MAX_LENGTH, "compoundName");
    }
}
