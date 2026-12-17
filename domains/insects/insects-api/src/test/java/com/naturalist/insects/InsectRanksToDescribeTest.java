package com.naturalist.insects;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class InsectRanksToDescribeTest {

    private static final Observer observer = Observer.forClass(InsectRanksToDescribeTest.class);

    @Test
    void aGenus_isValid() {
        MethodObserver methodObserver = observer.forMethod("aGenus_isValid");

        InvariantObservation result = methodObserver.observable(InsectRanksToDescribe.of(Set.of(InsectGenusName.of("vanessa"))), "event");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void aSpecies_isDescribable_forTheAdminsRedescribe() {
        MethodObserver methodObserver = observer.forMethod("aSpecies_isDescribable_forTheAdminsRedescribe");

        InvariantObservation result = methodObserver.observable(InsectRanksToDescribe.of(Set.of(InsectSpeciesName.of("vanessa-cardui"))), "event");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void aSubspecies_isNotDescribable() {
        MethodObserver methodObserver = observer.forMethod("aSubspecies_isNotDescribable");

        InvariantObservation result = methodObserver.observable(
                InsectRanksToDescribe.of(Set.of(InsectSubspeciesName.of("vanessa-cardui-cardui"))), "event");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".event.rankDescribable");
    }
}
