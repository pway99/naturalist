package com.naturalist.vertebrates;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class VertebrateRanksToDescribeTest {

    private static final Observer observer = Observer.forClass(VertebrateRanksToDescribeTest.class);

    @Test
    void aGenus_isValid() {
        MethodObserver methodObserver = observer.forMethod("aGenus_isValid");

        InvariantObservation result = methodObserver.observable(VertebrateRanksToDescribe.of(Set.of(VertebrateGenusName.of("misumena"))), "event");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void aSpecies_isDescribable_forTheAdminsRedescribe() {
        MethodObserver methodObserver = observer.forMethod("aSpecies_isDescribable_forTheAdminsRedescribe");

        InvariantObservation result = methodObserver.observable(VertebrateRanksToDescribe.of(Set.of(VertebrateSpeciesName.of("misumena-vatia"))), "event");

        assertThat(result.violations()).isEmpty();
    }
}
