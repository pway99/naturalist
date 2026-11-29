package com.naturalist.insects.lifestage;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.Description;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.LifeStageKind;
import com.naturalist.insects.LifeStageName;
import com.naturalist.insects.lifestage.AdultStage.FeedingHabit;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantSpeciesName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AdultStageTest {

    private static final Observer observer = Observer.forClass(AdultStageTest.class);
    private static final InsectSpeciesName SPECIES = InsectSpeciesName.of("battus-philenor");
    private static final String RULE = ".adult.nonFeedingHasNoNectar";

    @Test
    void nonFeedingHasNoNectar_holdsForANonFeedingAdultWithNoNectar() {
        assertThat(violationsOf(adult(FeedingHabit.NON_FEEDING, List.of()))).doesNotContain(RULE);
    }

    @Test
    void nonFeedingHasNoNectar_leavesEveryOtherHabitUnconstrained() {
        List<PlantSpeciesName> nectar = List.of(PlantSpeciesName.of("aristolochia-californica"));

        assertThat(violationsOf(adult(FeedingHabit.NECTAR, nectar))).doesNotContain(RULE);
        assertThat(violationsOf(adult(FeedingHabit.PREDATORY, nectar))).doesNotContain(RULE);
        assertThat(violationsOf(adult(null, nectar))).doesNotContain(RULE);
    }

    @Test
    void nonFeedingHasNoNectar_isViolatedWhenANonFeedingAdultListsNectar() {
        List<PlantSpeciesName> nectar = List.of(PlantSpeciesName.of("aristolochia-californica"));

        assertThat(violationsOf(adult(FeedingHabit.NON_FEEDING, nectar))).contains(RULE);
    }

    @Test
    void nonFeedingHasNoNectar_isNotReportedWhenNectarSourcesAreMissing() {
        assertThat(violationsOf(adult(FeedingHabit.NON_FEEDING, null)))
                .contains(".adult.nectarSources")
                .doesNotContain(RULE);
    }

    // Phenology and habitat are irrelevant to this rule, so they stay null (and are reported, not asserted).
    private static AdultStage adult(FeedingHabit habit, List<PlantSpeciesName> nectarSources) {
        Description description = new Description(
                RandomValue.string(), RandomValue.string(), RandomValue.string(), RandomValue.string());
        return new AdultStage(LifeStageName.of(SPECIES, LifeStageKind.ADULT), SPECIES, null, null, null,
                description, habit, nectarSources, null, null);
    }

    private static Set<String> violationsOf(AdultStage adult) {
        MethodObserver methodObserver = observer.forMethod("violationsOf");
        return methodObserver.observable(adult, "adult").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
