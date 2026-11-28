package com.naturalist.chemistry.reaction;

import com.naturalist.chemistry.element.ElementName;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class CationExchangeProfileTest {

    private static final Observer observer = Observer.forClass(CationExchangeProfileTest.class);

    @Test
    void profileWithZeroCapacityAndPositiveSelectivityIsValid() {
        MethodObserver methodObserver = observer.forMethod("profileWithZeroCapacityAndPositiveSelectivityIsValid");

        InvariantObservation observation = methodObserver.observable(profile("1.5", "0"), "p");

        assertThat(observation.violations()).isEmpty();
    }

    @Test
    void negativeCapacityAndNonPositiveSelectivityAreNotValid() {
        MethodObserver methodObserver = observer.forMethod("negativeCapacityAndNonPositiveSelectivityAreNotValid");

        InvariantObservation observation = methodObserver.observable(profile("0", "-0.1"), "p");

        assertThat(observation.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".p.selectivityCoefficient", ".p.exchangeCapacityCmolKg");
    }

    private static CationExchangeProfile profile(String selectivity, String capacity) {
        return new CationExchangeProfile(
                ElementName.of("calcium"),
                ElementName.of("potassium"),
                new BigDecimal(selectivity),
                new BigDecimal(capacity),
                "coco coir",
                "Ca2+ displaces K+");
    }
}
