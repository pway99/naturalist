package com.naturalist.insects.lifestage;

import com.naturalist.RandomValue;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.habitat.HabitatProfile;
import com.naturalist.habitat.HabitatZone;
import com.naturalist.habitat.LightRegime;
import com.naturalist.habitat.MoistureRegime;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.LifeStageKind;
import com.naturalist.insects.LifeStageName;
import com.naturalist.insects.TestInsectsIdentifiers;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantSpeciesName;
import org.junit.jupiter.api.Test;

import java.time.MonthDay;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link LifeStageRepository.LifeStageEntityRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 * Supplies LifeStage-specific identity constants and entity construction.
 */
interface InsectLifeStageEntityRepositoryTest
        extends EntityRepositoryTest<LifeStageName, LifeStage> {

    @Override
    LifeStageRepository.LifeStageEntityRepository repository();

    @Override
    default TestEntitySource<LifeStageName, LifeStage> source() {
        return db.getNamed(InsectLifeStageTestEntitySource.class);
    }

    @Override
    default LifeStageName notFoundName() {
        return TestInsectsIdentifiers.InsectSpecies.NotFound.lifeStageName;
    }

    @Override
    default List<LifeStageName> knownEntityNames() {
        return List.of(
                TestInsectsIdentifiers.InsectFamily.Tachinidae.LifeStages.Egg,
                TestInsectsIdentifiers.InsectFamily.Braconidae.LifeStages.Larva);
    }

    @Override
    default LifeStage newEntity() {
        return new EggStage(
                LifeStageName.of(InsectSpeciesName.of("test-species-xx"), LifeStageKind.EGG),
                InsectSpeciesName.of("test-species-xx"),
                phenology(),
                habitat(),
                null,
                description(),
                null, null, null);
    }

    @Override
    default LifeStage ghostEntity() {
        return new EggStage(
                LifeStageName.of(InsectSpeciesName.of("test-ghost-xx"), LifeStageKind.EGG),
                InsectSpeciesName.of("test-ghost-xx"),
                phenology(),
                habitat(),
                null,
                description(),
                null, null, null);
    }

    @Override
    default LifeStage modifiedEntity(LifeStage original) {
        Observer.forClass(InsectLifeStageEntityRepositoryTest.class).arguments("modifiedEntity", i -> i
                .observable(original, "original"))
                .throwWhenInvalid();
        return new EggStage(
                original.name(),
                original.parentName(),
                phenology(),
                habitat(),
                new StageChemistryRole(StageChemistryRole.Role.ACQUISITION, RandomValue.string(),
                        List.of(CompoundName.of("aristolochic-acid-i")), description()),
                description(),
                RandomValue.string(),
                RandomValue.string(),
                RandomValue.string());
    }

    @Test
    default void chemistryRole_compoundsRoundTripInOrder() {
        List<CompoundName> compounds = List.of(
                CompoundName.of("aristolochic-acid-ii"), CompoundName.of("aristolochic-acid-i"));
        LifeStageName name = LifeStageName.of(InsectSpeciesName.of("test-compounds-xx"), LifeStageKind.EGG);
        LifeStage stage = new EggStage(
                name,
                InsectSpeciesName.of("test-compounds-xx"),
                phenology(),
                habitat(),
                new StageChemistryRole(StageChemistryRole.Role.MATERNAL_TRANSFER, null, compounds, null),
                description(),
                null, null, null);

        repository().insert(stage);

        Optional<LifeStage> read = repository().getByName(name);
        assertThat(read).isPresent();
        assertThat(read.get().chemistryRole().compounds()).containsExactlyElementsOf(compounds);
    }

    @Test
    default void chemistryRole_descriptionRoundTrips_andNoneReadsAsNull() {
        Description written = description();
        EggStage with = eggOf(InsectSpeciesName.of("test-" + RandomValue.string()),
                new StageChemistryRole(StageChemistryRole.Role.ACQUISITION, null, List.of(), written));
        EggStage without = eggOf(InsectSpeciesName.of("test-" + RandomValue.string()),
                new StageChemistryRole(StageChemistryRole.Role.ACQUISITION, null, List.of(), null));

        repository().insert(with);
        repository().insert(without);

        assertThat(repository().getByName(with.name()).orElseThrow().chemistryRole().description()).isEqualTo(written);
        assertThat(repository().getByName(without.name()).orElseThrow().chemistryRole().description()).isNull();
    }

    @Test
    default void getByParentName_rejectsNull() {
        assertThatThrownBy(() -> repository().getByParentName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("parentName");
    }

    @Test
    default void getByParentName_returnsStagesForKnownParent() {
        InsectFamilyName tachinidae = TestInsectsIdentifiers.InsectFamily.Tachinidae.name;

        List<LifeStage> results = repository().getByParentName(tachinidae);

        assertThat(results)
                .extracting(stage -> NamedValues.value(stage.name()))
                .contains("tachinidae-egg");
    }

    @Test
    default void getByParentName_returnsEmptyForUnknownParent() {
        InsectFamilyName unknown = TestInsectsIdentifiers.InsectFamily.NotFound.name;

        List<LifeStage> results = repository().getByParentName(unknown);

        assertThat(results).isEmpty();
    }

    @Test
    default void getByParentNames_returnsStagesOfEveryNamedParent() {
        InsectSpeciesName first = InsectSpeciesName.of("test-" + RandomValue.string());
        InsectSpeciesName second = InsectSpeciesName.of("test-" + RandomValue.string());
        InsectSpeciesName other = InsectSpeciesName.of("test-" + RandomValue.string());
        repository().insert(eggOf(first, null));
        repository().insert(eggOf(second, null));
        repository().insert(eggOf(other, null));

        List<LifeStage> results = repository().getByParentNames(Set.of(first, second));

        assertThat(results).extracting(LifeStage::parentName).containsExactlyInAnyOrder(first, second);
    }

    @Test
    default void getByPlants_matchesHostPlantsAndNectarSources() {
        PlantSpeciesName host = PlantSpeciesName.of("test-" + RandomValue.string());
        PlantSpeciesName nectar = PlantSpeciesName.of("test-" + RandomValue.string());
        PlantSpeciesName unrelated = PlantSpeciesName.of("test-" + RandomValue.string());
        InsectSpeciesName species = InsectSpeciesName.of("test-" + RandomValue.string());
        LarvaStage larva = larvaOf(species, List.of(host));
        AdultStage adult = adultOf(species, List.of(nectar));
        LarvaStage elsewhere = larvaOf(InsectSpeciesName.of("test-" + RandomValue.string()), List.of(unrelated));
        repository().insert(larva);
        repository().insert(adult);
        repository().insert(elsewhere);

        List<LifeStage> results = repository().getByPlants(Set.of(host, nectar));

        assertThat(results).extracting(LifeStage::name).containsExactlyInAnyOrder(larva.name(), adult.name());
    }

    @Test
    default void getByCompounds_matchesChemistryRoleCompounds() {
        CompoundName wanted = CompoundName.of("test-" + RandomValue.string());
        CompoundName unrelated = CompoundName.of("test-" + RandomValue.string());
        EggStage with = eggOf(InsectSpeciesName.of("test-" + RandomValue.string()),
                new StageChemistryRole(StageChemistryRole.Role.ACQUISITION, null, List.of(unrelated, wanted), null));
        EggStage without = eggOf(InsectSpeciesName.of("test-" + RandomValue.string()),
                new StageChemistryRole(StageChemistryRole.Role.ACQUISITION, null, List.of(unrelated), null));
        repository().insert(with);
        repository().insert(without);

        List<LifeStage> results = repository().getByCompounds(Set.of(wanted));

        assertThat(results).extracting(LifeStage::name).containsExactly(with.name());
    }

    @Test
    default void getByEmptySet_isEmpty() {
        assertThat(repository().getByParentNames(Set.of())).isEmpty();
        assertThat(repository().getByPlants(Set.of())).isEmpty();
        assertThat(repository().getByCompounds(Set.of())).isEmpty();
    }

    @Test
    default void getByNullSet_isRefused() {
        assertThatThrownBy(() -> repository().getByParentNames(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("parentNames");
        assertThatThrownBy(() -> repository().getByPlants(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("plants");
        assertThatThrownBy(() -> repository().getByCompounds(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("compounds");
    }

    private static EggStage eggOf(InsectSpeciesName parent, StageChemistryRole role) {
        return new EggStage(LifeStageName.of(parent, LifeStageKind.EGG), parent, phenology(), habitat(),
                role, description(), null, null, null);
    }

    private static LarvaStage larvaOf(InsectSpeciesName parent, List<PlantSpeciesName> hostPlants) {
        return new LarvaStage(LifeStageName.of(parent, LifeStageKind.LARVA), parent, phenology(), habitat(),
                null, description(), null, hostPlants, List.of(), null, null);
    }

    private static AdultStage adultOf(InsectSpeciesName parent, List<PlantSpeciesName> nectarSources) {
        return new AdultStage(LifeStageName.of(parent, LifeStageKind.ADULT), parent, phenology(), habitat(),
                null, description(), null, nectarSources, null, null);
    }

    private static StagePhenology phenology() {
        return new StagePhenology(
                List.of(new StagePhenology.ActivityWindow(
                        MonthDay.of(4, 1), MonthDay.of(6, 15), MonthDay.of(10, 15), null)),
                null);
    }

    private static StageHabitat habitat() {
        return new StageHabitat(
                new HabitatProfile(
                        Set.of(HabitatZone.CULTIVATED),
                        MoistureRegime.MESIC,
                        LightRegime.PARTIAL_SUN,
                        null),
                null, null, null);
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
