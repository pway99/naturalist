package com.naturalist.taxonomy;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A genus and a species may be missing; one that is given is written as its rank is. */
class TaxonomicClassificationTest {

    private static final Observer observer = Observer.forClass(TaxonomicClassificationTest.class);

    @Test
    void familyAlone_isValid() {
        MethodObserver methodObserver = observer.forMethod("familyAlone_isValid");

        InvariantObservation result = methodObserver.observable(classification(null, null), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void genusAndSpecies_areValid() {
        MethodObserver methodObserver = observer.forMethod("genusAndSpecies_areValid");

        InvariantObservation result = methodObserver.observable(classification("Apis", "mellifera"), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void lowerCaseGenus_isRefused() {
        MethodObserver methodObserver = observer.forMethod("lowerCaseGenus_isRefused");

        InvariantObservation result = methodObserver.observable(classification("apis", "mellifera"), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.genus");
    }

    @Test
    void capitalisedSpecies_isRefused() {
        MethodObserver methodObserver = observer.forMethod("capitalisedSpecies_isRefused");

        InvariantObservation result = methodObserver.observable(classification("Apis", "Mellifera"), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.species");
    }

    private static TaxonomicClassification classification(String genus, String species) {
        return new TaxonomicClassification(TaxonomicOrder.of("Hymenoptera"), TaxonomicFamily.of("Apidae"),
                genus == null ? null : TaxonomicGenus.of(genus),
                species == null ? null : TaxonomicSpecies.of(species));
    }
}
