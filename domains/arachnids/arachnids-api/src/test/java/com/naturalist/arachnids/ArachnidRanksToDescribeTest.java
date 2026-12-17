package com.naturalist.arachnids;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ArachnidRanksToDescribeTest {

    private static final Observer observer = Observer.forClass(ArachnidRanksToDescribeTest.class);

    @Test
    void aGenus_isValid() {
        MethodObserver methodObserver = observer.forMethod("aGenus_isValid");

        InvariantObservation result = methodObserver.observable(ArachnidRanksToDescribe.of(Set.of(ArachnidGenusName.of("misumena"))), "event");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void aSpecies_isNotDescribable() {
        MethodObserver methodObserver = observer.forMethod("aSpecies_isNotDescribable");

        InvariantObservation result = methodObserver.observable(ArachnidRanksToDescribe.of(Set.of(ArachnidSpeciesName.of("misumena-vatia"))), "event");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".event.rankDescribable");
    }
}
