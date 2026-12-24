package com.naturalist.chemistry.compound;

import com.naturalist.RandomValue;
import com.naturalist.chemistry.TestChemistryIdentifiers;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link CompoundRepository.DepictionRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 * Supplies CompoundDepiction-specific identity constants and entity construction.
 */
interface DepictionEntityRepositoryTest
        extends EntityRepositoryTest<DepictionId, CompoundDepiction> {

    @Override
    CompoundRepository.DepictionRepository repository();

    @Override
    default TestEntitySource<DepictionId, CompoundDepiction> source() {
        return db.getNamed(CompoundDepictionTestEntitySource.class);
    }

    @Override
    default DepictionId notFoundName() {
        return TestChemistryIdentifiers.Compounds.NotFound.depictionId;
    }

    @Override
    default List<DepictionId> knownEntityNames() {
        return List.of(
                TestChemistryIdentifiers.Compounds.CalciumSulfateDihydrate.depictionId,
                TestChemistryIdentifiers.Compounds.FormicAcid.depictionId);
    }

    /**
     * The compound repository of the same store, so a test can catalogue a compound of its own.
     */
    CompoundRepository.CompoundEntityRepository compounds();

    /**
     * Catalogues a compound that only this test knows, so no depiction references it yet: gypsum's chemistry under a
     * fresh name, common name and formula (each unique). It satisfies the compound FK and the unique-on-compoundName constraint without
     * relying on any catalogued compound lacking a drawing.
     */
    default CompoundName compoundWithoutDepiction() {
        Compound gypsum = db.getNamed(CompoundTestEntitySource.class)
                .getByName(TestChemistryIdentifiers.Compounds.CalciumSulfateDihydrate.name)
                .orElseThrow();
        CompoundClassification classification = gypsum.classification();
        Compound undrawn = new Compound(
                CompoundName.of(RandomValue.string()),
                RandomValue.string(),
                new CompoundClassification(
                        RandomValue.string(),
                        classification.molecularWeight(),
                        classification.phCharacter(),
                        classification.chemicalNature(),
                        classification.physicalForm(),
                        classification.structuralType(),
                        classification.functionalRoles(),
                        classification.constituentElements()),
                gypsum.solubility(),
                gypsum.bioavailability(),
                gypsum.volatilization(),
                gypsum.safety(),
                gypsum.omriListed(),
                gypsum.cdfaRegistered(),
                gypsum.properties());
        compounds().insert(undrawn);
        return undrawn.name();
    }

    @Override
    default CompoundDepiction newEntity() {
        return new CompoundDepiction(
                DepictionId.create(),
                compoundWithoutDepiction(),
                RandomValue.string(),
                RandomValue.string());
    }

    @Override
    default CompoundDepiction ghostEntity() {
        // FK check is skipped on the update-not-found path because
        // EntityNotFoundException fires before preSaveChecks.
        return new CompoundDepiction(
                DepictionId.create(),
                CompoundName.of(RandomValue.string()),
                RandomValue.string(),
                RandomValue.string());
    }

    @Override
    default CompoundDepiction modifiedEntity(CompoundDepiction original) {
        return new CompoundDepiction(
                original.id(),
                original.compoundName(),
                RandomValue.string(),
                RandomValue.string());
    }

    // =========================================================================
    // getByCompoundName — FK-unique lookup
    // =========================================================================

    @Test
    default void getByCompoundName_nullArgument() {
        assertThatThrownBy(() -> repository().getByCompoundName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("compoundName");
    }

    @Test
    default void getByCompoundName_unknownCompound_returnsEmpty() {
        assertThat(repository().getByCompoundName(TestChemistryIdentifiers.Compounds.NotFound.name))
                .isEmpty();
    }

    @Test
    default void getByCompoundName_knownCompound_returnsDepiction() {
        CompoundName knownCompound = TestChemistryIdentifiers.Compounds.CalciumSulfateDihydrate.name;
        DepictionId expectedId = TestChemistryIdentifiers.Compounds.CalciumSulfateDihydrate.depictionId;
        CompoundDepiction expected = source().getByName(expectedId).orElseThrow();

        Optional<CompoundDepiction> result = repository().getByCompoundName(knownCompound);

        assertThat(result).isPresent();
        assertEntityEquals(result.get(), expected);
    }

    // =========================================================================
    // getAllDepictedCompoundNames
    // =========================================================================

    @Test
    default void getAllDepictedCompoundNames_returnsAllDepictedCompounds() {
        List<CompoundName> result = repository().getAllDepictedCompoundNames();

        assertThat(result).contains(
                TestChemistryIdentifiers.Compounds.CalciumSulfateDihydrate.name,
                TestChemistryIdentifiers.Compounds.FormicAcid.name);
        assertThat(result).doesNotContain(TestChemistryIdentifiers.Compounds.NotFound.name);
    }
}
