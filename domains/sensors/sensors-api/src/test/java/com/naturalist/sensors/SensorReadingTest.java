package com.naturalist.sensors;

import com.naturalist.measurements.ElectricalConductivity;
import com.naturalist.measurements.MoisturePercent;
import com.naturalist.zone.ZoneId;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Only some sensors measure conductivity; one that is given is a valid conductivity. */
class SensorReadingTest {

    private static final Observer observer = Observer.forClass(SensorReadingTest.class);

    @Test
    void noConductivity_isValid() {
        MethodObserver methodObserver = observer.forMethod("noConductivity_isValid");

        InvariantObservation result = methodObserver.observable(reading(null), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void conductivity_isValid() {
        MethodObserver methodObserver = observer.forMethod("conductivity_isValid");

        InvariantObservation result = methodObserver.observable(reading("0.50"), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void negativeConductivity_isRefused() {
        MethodObserver methodObserver = observer.forMethod("negativeConductivity_isRefused");

        InvariantObservation result = methodObserver.observable(reading("-0.10"), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.ecDsPerMeter");
    }

    private static SensorReading reading(String ecDsPerMeter) {
        return new SensorReading(SensorReadingId.create(), SensorName.of("backyard-ec"), ZoneId.create(), null,
                Instant.parse("2026-04-15T08:00:00Z"), 277, MoisturePercent.of(new BigDecimal("59.0")),
                ecDsPerMeter == null ? null : ElectricalConductivity.of(new BigDecimal(ecDsPerMeter)), null, null);
    }
}
