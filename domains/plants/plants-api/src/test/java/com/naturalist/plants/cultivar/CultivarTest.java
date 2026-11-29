package com.naturalist.plants.cultivar;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantSpeciesName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CultivarTest {

    private static final Observer observer = Observer.forClass(CultivarTest.class);

    @Test
    void fullyPopulatedCultivarIsValid() {
        MethodObserver methodObserver = observer.forMethod("fullyPopulatedCultivarIsValid");
        Cultivar cultivar = new Cultivar(
                CultivarName.of("italian-pear-nicks"),
                PlantSpeciesName.of("solanum-lycopersicum"),
                "Italian Pear (Nick's)",
                description(),
                VarietyType.OPEN_POLLINATED,
                FruitType.PASTE,
                SeedSavingPolicy.SAVE_ANNUALLY,
                "50+ year family lineage",
                "founding generation of the Sacramento Valley adaptation program");

        InvariantObservation result = methodObserver.namedEntity(cultivar, "cultivar");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullFruitTypeIsValidForNonFruitingCultivars() {
        // Leaf herbs (basil, parsley) carry a null fruitType — the enum is
        // tomato-specific and a non-fruiting cultivar has nothing to say here.
        MethodObserver methodObserver = observer.forMethod("nullFruitTypeIsValidForNonFruitingCultivars");
        Cultivar cultivar = new Cultivar(
                CultivarName.of("genovese-basil"),
                PlantSpeciesName.of("ocimum-basilicum"),
                "Genovese Basil",
                description(),
                VarietyType.OPEN_POLLINATED,
                null,
                SeedSavingPolicy.SAVE_ANNUALLY,
                null,
                null);

        InvariantObservation result = methodObserver.namedEntity(cultivar, "cultivar");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void blankCommonNameIsInvalid() {
        MethodObserver methodObserver = observer.forMethod("blankCommonNameIsInvalid");
        Cultivar cultivar = new Cultivar(
                CultivarName.of("amish-paste"),
                PlantSpeciesName.of("solanum-lycopersicum"),
                "   ",
                description(),
                VarietyType.UNKNOWN,
                FruitType.PASTE,
                SeedSavingPolicy.CONDITIONAL,
                null,
                null);

        InvariantObservation result = methodObserver.namedEntity(cultivar, "cultivar");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".cultivar.commonName");
    }

    @Test
    void allNullComponentsReportEveryViolation() {
        MethodObserver methodObserver = observer.forMethod("allNullComponentsReportEveryViolation");
        Cultivar cultivar = new Cultivar(null, null, null, null, null, null, null, null, null);

        InvariantObservation result = methodObserver.namedEntity(cultivar, "cultivar");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".cultivar.name",
                        ".cultivar.plantName",
                        ".cultivar.commonName",
                        ".cultivar.description",
                        ".cultivar.varietyType",
                        ".cultivar.seedSavingPolicy");
    }

    @Test
    void seedSavingPredicatesReadTheirEnums() {
        Cultivar openPollinated = new Cultivar(
                CultivarName.of("italian-pear-nicks"),
                PlantSpeciesName.of("solanum-lycopersicum"),
                "Italian Pear (Nick's)",
                description(),
                VarietyType.OPEN_POLLINATED,
                FruitType.PASTE,
                SeedSavingPolicy.SAVE_ANNUALLY,
                null,
                null);
        Cultivar hybrid = new Cultivar(
                CultivarName.of("sungold-cherry"),
                PlantSpeciesName.of("solanum-lycopersicum"),
                "Sungold Cherry",
                description(),
                VarietyType.HYBRID_F1,
                FruitType.CHERRY,
                SeedSavingPolicy.DO_NOT_SAVE,
                null,
                null);

        assertThat(openPollinated.breedsTrueFromSeed()).isTrue();
        assertThat(openPollinated.requiresSeedSaving()).isTrue();
        assertThat(openPollinated.isSauceVariety()).isTrue();
        assertThat(hybrid.breedsTrueFromSeed()).isFalse();
        assertThat(hybrid.requiresSeedSaving()).isFalse();
        assertThat(hybrid.isSauceVariety()).isFalse();
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
