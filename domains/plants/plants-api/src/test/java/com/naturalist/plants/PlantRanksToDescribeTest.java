package com.naturalist.plants;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PlantRanksToDescribeTest {

    private static final Observer observer = Observer.forClass(PlantRanksToDescribeTest.class);

    @Test
    void aGenus_isValid() {
        MethodObserver methodObserver = observer.forMethod("aGenus_isValid");

        InvariantObservation result = methodObserver.observable(PlantRanksToDescribe.of(Set.of(PlantGenusName.of("thymus"))), "event");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void aSpecies_isNotDescribable() {
        MethodObserver methodObserver = observer.forMethod("aSpecies_isNotDescribable");

        InvariantObservation result = methodObserver.observable(PlantRanksToDescribe.of(Set.of(PlantSpeciesName.of("thymus-vulgaris"))), "event");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".event.rankDescribable");
    }
}
