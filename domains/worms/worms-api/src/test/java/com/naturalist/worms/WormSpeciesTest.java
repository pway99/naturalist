package com.naturalist.worms;

import com.naturalist.fieldnotes.Description;
import com.naturalist.taxonomy.TaxonomicClassification;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A casting rate may be unknown; a known one is not negative. */
class WormSpeciesTest {

    private static final Observer observer = Observer.forClass(WormSpeciesTest.class);

    @Test
    void unknownCastingRate_isValid() {
        MethodObserver methodObserver = observer.forMethod("unknownCastingRate_isValid");

        InvariantObservation result = methodObserver.observable(worm(null), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void noCastings_isValid() {
        MethodObserver methodObserver = observer.forMethod("noCastings_isValid");

        InvariantObservation result = methodObserver.observable(worm(0.0), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void negativeCastingRate_isRefused() {
        MethodObserver methodObserver = observer.forMethod("negativeCastingRate_isRefused");

        InvariantObservation result = methodObserver.observable(worm(-0.01), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.castingRateGPerDayPerWorm");
    }

    private static WormSpecies worm(Double castingRate) {
        return new WormSpecies(WormName.of("lumbricus-sp"), new TaxonomicClassification(
                        TaxonomicOrder.of("Haplotaxida"), TaxonomicFamily.of("Lumbricidae"), TaxonomicGenus.of("Lumbricus"), null),
                Description.PLACEHOLDER, 20, castingRate, null);
    }
}
