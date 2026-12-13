package com.naturalist.plants.phytochemistry;

import com.naturalist.RandomValue;
import com.naturalist.chemistry.TestChemistryIdentifiers;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantFamilyName;
import com.naturalist.plants.PlantRankName;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.TestPlantsIdentifiers;
import com.naturalist.plants.phytochemistry.role.PhytochemicalRole;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link PhytochemicalConstituentRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 * Supplies PhytochemicalConstituent-specific identity constants and entity
 * construction. The cross-domain {@code compoundName} soft FK uses
 * {@link TestChemistryIdentifiers} constants — the chemistry catalog is the
 * authoritative store, and the test fixtures must reference real compound
 * slugs so the entity passes record invariants.
 */
interface PlantPhytochemicalConstituentRepositoryTest
        extends EntityRepositoryTest<PhytochemicalConstituentName, PhytochemicalConstituent> {

    @Override
    PhytochemicalConstituentRepository repository();

    @Override
    default TestEntitySource<PhytochemicalConstituentName, PhytochemicalConstituent> source() {
        return db.getNamed(PlantPhytochemicalConstituentTestEntitySource.class);
    }

    @Override
    default PhytochemicalConstituentName notFoundName() {
        return TestPlantsIdentifiers.Plants.NotFound.constituentName;
    }

    @Override
    default List<PhytochemicalConstituentName> knownEntityNames() {
        return List.of(
                TestPlantsIdentifiers.Plants.CaliforniaPipevine.Constituents.AristolochicAcidI,
                TestPlantsIdentifiers.PlantGenera.Thymus.Constituents.Thymol
        );
    }

    @Override
    default PhytochemicalConstituent newEntity() {
        return new PhytochemicalConstituent(
                PhytochemicalConstituentName.of("test-" + RandomValue.string()),
                TestPlantsIdentifiers.Plants.CaliforniaPipevine.name,
                TestChemistryIdentifiers.Compounds.Thymol.name,
                description(),
                PhytochemicalCategory.ALKALOID,
                Set.of(new PhytochemicalRole.HerbivoreDeterrent()),
                Set.of(PlantTissue.LEAF),
                InductionMode.CONSTITUTIVE,
                null);
    }

    @Override
    default PhytochemicalConstituent ghostEntity() {
        return new PhytochemicalConstituent(
                PhytochemicalConstituentName.of("ghost-" + RandomValue.string()),
                TestPlantsIdentifiers.Plants.Borage.name,
                TestChemistryIdentifiers.Compounds.Azadirachtin.name,
                description(),
                PhytochemicalCategory.TERPENOID,
                Set.of(new PhytochemicalRole.AntiFungal()),
                Set.of(PlantTissue.LEAF, PlantTissue.STEM),
                InductionMode.INDUCED,
                "fictitious test fixture");
    }

    @Override
    default PhytochemicalConstituent modifiedEntity(PhytochemicalConstituent original) {
        Observer.forClass(PlantPhytochemicalConstituentRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        PlantSpeciesName flippedPlant = original.plantName()
                .equals(TestPlantsIdentifiers.Plants.CaliforniaPipevine.name)
                ? TestPlantsIdentifiers.Plants.Borage.name
                : TestPlantsIdentifiers.Plants.CaliforniaPipevine.name;
        CompoundName flippedCompound = original.compoundName()
                .equals(TestChemistryIdentifiers.Compounds.Thymol.name)
                ? TestChemistryIdentifiers.Compounds.Azadirachtin.name
                : TestChemistryIdentifiers.Compounds.Thymol.name;
        PhytochemicalCategory flippedCategory = original.category() == PhytochemicalCategory.ALKALOID
                ? PhytochemicalCategory.TERPENOID
                : PhytochemicalCategory.ALKALOID;
        InductionMode flippedInduction = original.induction() == InductionMode.CONSTITUTIVE
                ? InductionMode.INDUCED
                : InductionMode.CONSTITUTIVE;
        Set<PhytochemicalRole> flippedRoles = original.roles().stream()
                .anyMatch(r -> r instanceof PhytochemicalRole.HerbivoreDeterrent)
                ? Set.of(new PhytochemicalRole.AntiFungal(), new PhytochemicalRole.Pharmaceutical())
                : Set.of(new PhytochemicalRole.HerbivoreDeterrent());
        Set<PlantTissue> flippedTissues = original.tissues().contains(PlantTissue.LEAF)
                ? Set.of(PlantTissue.ROOT, PlantTissue.STEM)
                : Set.of(PlantTissue.LEAF);
        return new PhytochemicalConstituent(
                original.name(),
                flippedPlant,
                flippedCompound,
                description(),
                flippedCategory,
                flippedRoles,
                flippedTissues,
                flippedInduction,
                RandomValue.string());
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    @Test
    default void getByPlantName_rejectsNull() {
        assertThatThrownBy(() -> repository().getByPlantName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("plantName");
    }

    @Test
    default void getByPlantName_returnsConstituentsWithMatchingPlantName() {
        List<PhytochemicalConstituent> results = repository().getByPlantName(
                TestPlantsIdentifiers.Plants.CaliforniaPipevine.name);

        assertThat(results)
                .extracting(PhytochemicalConstituent::name)
                .extracting(PhytochemicalConstituentName::value)
                .contains(
                        "aristolochia-californica-aristolochic-acid-i",
                        "aristolochia-californica-aristolochic-acid-ii");
    }

    @Test
    default void getByPlantName_returnsEmptyForUnknownPlant() {
        List<PhytochemicalConstituent> results = repository().getByPlantName(TestPlantsIdentifiers.Plants.NotFound.name);

        assertThat(results).isEmpty();
    }

    @Test
    default void getByCompoundName_rejectsNull() {
        assertThatThrownBy(() -> repository().getByCompoundName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("compoundName");
    }

    @Test
    default void getByCompoundName_returnsConstituentsAcrossPlants() {
        // The cross-domain reverse lookup that PlantsCompoundReferences depends on:
        // "which plants are known to produce this compound?"
        List<PhytochemicalConstituent> results = repository().getByCompoundName(
                TestChemistryIdentifiers.Compounds.Thymol.name);

        // The thymol constituent was re-keyed to the genus thymus in the 2026-08-16
        // rank audit (M2e), when creeping-thyme demoted from species to genus rank.
        assertThat(results)
                .extracting(PhytochemicalConstituent::name)
                .extracting(PhytochemicalConstituentName::value)
                .contains("thymus-thymol");
    }

    @Test
    default void getByCompoundName_returnsEmptyForUnknownCompound() {
        List<PhytochemicalConstituent> results = repository().getByCompoundName(CompoundName.of("unobtainium-oxide"));

        assertThat(results).isEmpty();
    }

    @Test
    default void getByPlantNames_returnsConstituentsAcrossMixedRanks() {
        List<PhytochemicalConstituent> results = repository().getByPlantNames(Set.of(
                TestPlantsIdentifiers.Plants.CaliforniaPipevine.name,
                TestPlantsIdentifiers.PlantGenera.Thymus.name));

        assertThat(results)
                .extracting(PhytochemicalConstituent::name)
                .extracting(PhytochemicalConstituentName::value)
                .contains(
                        "aristolochia-californica-aristolochic-acid-i",
                        "aristolochia-californica-aristolochic-acid-ii",
                        "thymus-thymol")
                .doesNotContain("viola-odorata-violacin");
    }

    @Test
    default void getByPlantNames_doesNotMatchPairsAcrossRanks() {
        // Same slug at a different rank is a different plant: the (rank, name) pair is the key.
        List<PhytochemicalConstituent> results = repository().getByPlantNames(Set.of(
                PlantFamilyName.of("thymus")));

        assertThat(results).isEmpty();
    }

    @Test
    default void getByPlantNames_returnsEmptyForEmptySet() {
        assertThat(repository().getByPlantNames(Set.of())).isEmpty();
    }

    @Test
    default void getByPlantNames_rejectsNullSetAndNullElement() {
        assertThatThrownBy(() -> repository().getByPlantNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("plantNames");
        Set<PlantRankName> withNull = new HashSet<>();
        withNull.add(TestPlantsIdentifiers.PlantGenera.Thymus.name);
        withNull.add(null);
        assertThatThrownBy(() -> repository().getByPlantNames(withNull))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("plantNames");
    }

    @Test
    default void getByCompoundNames_returnsConstituentsOfEveryNamedCompound() {
        List<PhytochemicalConstituent> results = repository().getByCompoundNames(Set.of(
                TestChemistryIdentifiers.Compounds.Thymol.name,
                CompoundName.of("aristolochic-acid-i")));

        assertThat(results)
                .extracting(PhytochemicalConstituent::name)
                .extracting(PhytochemicalConstituentName::value)
                .contains("thymus-thymol", "aristolochia-californica-aristolochic-acid-i")
                .doesNotContain("aristolochia-californica-aristolochic-acid-ii");
    }

    @Test
    default void getByCompoundNames_returnsEmptyForEmptySet() {
        assertThat(repository().getByCompoundNames(Set.of())).isEmpty();
    }

    @Test
    default void getByCompoundNames_rejectsNullSetAndNullElement() {
        assertThatThrownBy(() -> repository().getByCompoundNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("compoundNames");
        Set<CompoundName> withNull = new HashSet<>();
        withNull.add(TestChemistryIdentifiers.Compounds.Thymol.name);
        withNull.add(null);
        assertThatThrownBy(() -> repository().getByCompoundNames(withNull))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("compoundNames");
    }
}
