package com.naturalist.zone.subzone;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Pest pressure is resolved no earlier than it was detected. */
class PestPressureRecordTest {

    private static final Observer observer = Observer.forClass(PestPressureRecordTest.class);
    private static final LocalDate DETECTED = LocalDate.of(2026, 4, 7);

    @Test
    void unresolved_isValid() {
        MethodObserver methodObserver = observer.forMethod("unresolved_isValid");

        InvariantObservation result = methodObserver.observable(pressure(null), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void resolvedOnTheDayItWasDetected_isValid() {
        MethodObserver methodObserver = observer.forMethod("resolvedOnTheDayItWasDetected_isValid");

        InvariantObservation result = methodObserver.observable(pressure(DETECTED), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void resolvedBeforeItWasDetected_isRefused() {
        MethodObserver methodObserver = observer.forMethod("resolvedBeforeItWasDetected_isRefused");

        InvariantObservation result = methodObserver.observable(pressure(DETECTED.minusDays(1)), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.resolvedNotBeforeDetected");
    }

    private static PestPressureRecord pressure(LocalDate resolved) {
        return new PestPressureRecord(PestPressureRecord.Pathogen.THRIPS, PestPressureRecord.PestSeverity.HIGH,
                DETECTED, resolved, 2026, null);
    }
}
