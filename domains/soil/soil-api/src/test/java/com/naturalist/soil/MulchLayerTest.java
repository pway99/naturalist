package com.naturalist.soil;

import com.naturalist.measurements.DepthInches;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** A mulch layer is replaced no earlier than it was applied. */
class MulchLayerTest {

    private static final Observer observer = Observer.forClass(MulchLayerTest.class);
    private static final LocalDate APPLIED = LocalDate.of(2026, 4, 7);

    @Test
    void stillInPlace_isValid() {
        MethodObserver methodObserver = observer.forMethod("stillInPlace_isValid");

        InvariantObservation result = methodObserver.observable(mulch(null), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void replacedOnTheDayItWasApplied_isValid() {
        MethodObserver methodObserver = observer.forMethod("replacedOnTheDayItWasApplied_isValid");

        InvariantObservation result = methodObserver.observable(mulch(APPLIED), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void replacedBeforeItWasApplied_isRefused() {
        MethodObserver methodObserver = observer.forMethod("replacedBeforeItWasApplied_isRefused");

        InvariantObservation result = methodObserver.observable(mulch(APPLIED.minusDays(1)), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.replacedNotBeforeApplied");
    }

    private static MulchLayer mulch(LocalDate replaced) {
        return new MulchLayer(MulchType.STRAW, DepthInches.of(new BigDecimal("2.0")), APPLIED, replaced, null);
    }
}
