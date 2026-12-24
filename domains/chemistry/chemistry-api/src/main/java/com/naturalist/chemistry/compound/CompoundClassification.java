package com.naturalist.chemistry.compound;

import com.naturalist.chemistry.compound.role.FunctionalRole;
import com.naturalist.chemistry.compound.structure.StructuralType;
import com.naturalist.chemistry.element.PeriodicElement;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Chemical classification facts for a compound — what it is, not who it is.
 * <p>
 * {@code CompoundClassification} is a {@link ValueObject} owned by {@link Compound}. It groups the
 * physical-chemical identity fields that define a compound's classification along four
 * orthogonal axes — {@link ChemicalNature}, {@link PhysicalForm},
 * {@link StructuralType}, and a set of {@link FunctionalRole}s — together with
 * formula, molecular weight, pH character, and constituent elements.
 * <p>
 * The {@link StructuralType} axis is required (non-null). For inorganic
 * compounds the value is the explicit {@link StructuralType.Inorganic} or
 * {@link StructuralType.Element} permit, so a consumer never has to infer
 * meaning from a missing value: every compound in the catalog carries a
 * positive answer on this axis.
 * <p>
 * Identity (slug, common name, persistence key) lives on {@link Compound}.
 * Profile data (solubility, bioavailability, etc.) lives on {@link Compound}.
 * {@code CompoundClassification} carries only the classification facts.
 */
public record CompoundClassification(
        String formula,
        @Nullable MolecularWeight molecularWeight,
        PhCharacter phCharacter,
        ChemicalNature chemicalNature,
        PhysicalForm physicalForm,
        StructuralType structuralType,
        Set<FunctionalRole> functionalRoles,
        Set<PeriodicElement> constituentElements
) implements ValueObject {

    /** The longest formula the store holds (the {@code compound.formula} column). */
    public static final Integer MAX_FORMULA_LENGTH = 64;

    public boolean isPHNeutral() {
        return phCharacter == PhCharacter.NEUTRAL;
    }

    public boolean isAcidic() {
        return phCharacter == PhCharacter.ACIDIC ||
                phCharacter == PhCharacter.STRONGLY_ACIDIC;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(formula, "formula")
                .maxLength(formula, MAX_FORMULA_LENGTH, "formula")
                .namedValueOrNull(molecularWeight, "molecularWeight")
                .notNull(phCharacter, "phCharacter")
                .notNull(chemicalNature, "chemicalNature")
                .notNull(physicalForm, "physicalForm")
                .valueObject(structuralType, "structuralType")
                .notEmpty(functionalRoles, "functionalRoles")
                .valueObjectCollection(functionalRoles, "functionalRoles")
                .notEmpty(constituentElements, "constituentElements");
    }
}
