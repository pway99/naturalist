package com.naturalist.plants;

import com.naturalist.RandomValue;
import com.naturalist.biogeography.SacramentoValley;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PlantSpeciesTest {

    private static final Observer observer = Observer.forClass(PlantSpeciesTest.class);

    @Test
    void fullyPopulatedPlantIsValid() {
        MethodObserver methodObserver = observer.forMethod("fullyPopulatedPlantIsValid");
        PlantSpecies plant = plant(GrowthHabit.VINE, LifeCycle.PERENNIAL);

        InvariantObservation result = methodObserver.namedEntity(plant, "plant");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void emptyBioregionsAndCommonNamesAreValid() {
        // An empty nativeBioregions set means "no asserted native range", not
        // "unknown" — it is a legal encoding, not a missing value. Same for
        // commonNames: "no asserted vernacular name yet".
        MethodObserver methodObserver = observer.forMethod("emptyBioregionsAndCommonNamesAreValid");
        PlantSpecies plant = new PlantSpecies(
                PlantSpeciesName.of("borago-officinalis"),
                PlantGenusName.of("borago"),
                TaxonomicSpecies.of("officinalis"),
                description(),
                GrowthHabit.FORB_HERB,
                LifeCycle.ANNUAL,
                Set.of(),
                Set.of(), null);

        InvariantObservation result = methodObserver.namedEntity(plant, "plant");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void allNullComponentsReportEveryViolation() {
        MethodObserver methodObserver = observer.forMethod("allNullComponentsReportEveryViolation");
        PlantSpecies plant = new PlantSpecies(null, null, null, null, null, null, null, null, null);

        InvariantObservation result = methodObserver.namedEntity(plant, "plant");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".plant.name",
                        ".plant.genusName",
                        ".plant.epithet",
                        ".plant.description",
                        ".plant.growthHabit",
                        ".plant.lifeCycle",
                        ".plant.nativeBioregions",
                        ".plant.commonNames");
    }


    @Test
    void isNativeToReadsTheBioregionSet() {
        PlantSpecies plant = plant(GrowthHabit.VINE, LifeCycle.PERENNIAL);

        assertThat(plant.isNativeTo(new SacramentoValley())).isTrue();
    }

    private static PlantSpecies plant(GrowthHabit growthHabit, LifeCycle lifeCycle) {
        return new PlantSpecies(
                PlantSpeciesName.of("aristolochia-californica"),
                PlantGenusName.of("aristolochia"),
                TaxonomicSpecies.of("californica"),
                description(),
                growthHabit,
                lifeCycle,
                Set.of(new SacramentoValley()),
                Set.of(CommonName.of("California Pipevine")), null);
    }


    /** A common name past {@link CommonName#MAX_LABEL_LENGTH} is reported by the species's own invariants. */
    @Test
    void overLongCommonNameIsReported() {
        MethodObserver methodObserver = observer.forMethod("overLongCommonNameIsReported");
        PlantSpecies plant = new PlantSpecies(
                PlantSpeciesName.of("aristolochia-californica"),
                PlantGenusName.of("aristolochia"),
                TaxonomicSpecies.of("californica"),
                description(),
                GrowthHabit.VINE,
                LifeCycle.PERENNIAL,
                Set.of(new SacramentoValley()),
                Set.of(CommonName.of("x".repeat(CommonName.MAX_LABEL_LENGTH + 1))), null);

        InvariantObservation result = methodObserver.namedEntity(plant, "plant");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".plant.commonNames.[0].label");
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
