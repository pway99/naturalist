package com.naturalist.sensors;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.measurements.ElectricalConductivity;
import com.naturalist.measurements.MoisturePercent;
import com.naturalist.measurements.TemperatureCelsius;
import com.naturalist.zone.ZoneId;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

    @Test
    void temperature_isRefusedOnlyBelowAbsoluteZero() {
        assertThat(violations(warmed("-273.15"))).isEmpty();
        assertThat(violations(warmed("84.8"))).isEmpty();
        assertThat(violations(warmed("-273.16"))).containsExactly(".subject.temperatureCelsius");
    }

    @Test
    void thiobacillus_isActiveFrom25Celsius_andNotWithoutATemperature() {
        assertThat(warmed("25.0").isAboveThiobacillusActivationThreshold()).isTrue();
        assertThat(warmed("24.9").isAboveThiobacillusActivationThreshold()).isFalse();
        assertThat(reading(null).isAboveThiobacillusActivationThreshold()).isFalse();
    }

    private static Set<String> violations(SensorReading reading) {
        MethodObserver methodObserver = observer.forMethod("violations");
        return methodObserver.observable(reading, "subject")
                .violationNamesRemovingPrefix(methodObserver.observationPoint());
    }

    private static SensorReading warmed(String celsius) {
        return reading(null, TemperatureCelsius.of(new BigDecimal(celsius)));
    }

    private static SensorReading reading(String ecDsPerMeter) {
        return reading(ecDsPerMeter, null);
    }

    private static SensorReading reading(String ecDsPerMeter, TemperatureCelsius temperature) {
        return new SensorReading(SensorReadingId.create(), SensorName.of("backyard-ec"), ZoneId.create(), null,
                Instant.parse("2026-04-15T08:00:00Z"), 277, MoisturePercent.of(new BigDecimal("59.0")),
                ecDsPerMeter == null ? null : ElectricalConductivity.of(new BigDecimal(ecDsPerMeter)), temperature,
                null);
    }

    @Test
    void wateringTrigger_isComparedAsAPercentage() {
        assertThat(reading(null).isBelowWateringTrigger(new BigDecimal("59.0"))).isTrue();
        assertThat(reading(null).isBelowWateringTrigger(new BigDecimal("55.0"))).isFalse();
        assertThat(reading(null).isApproachingWateringTrigger(new BigDecimal("55.0"))).isTrue();
        assertThat(reading(null).isApproachingWateringTrigger(new BigDecimal("40.0"))).isFalse();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-0.1", "100.1"})
    void wateringTrigger_thatIsNoPercentage_isRefused(BigDecimal trigger) {
        assertThatThrownBy(() -> reading(null).isBelowWateringTrigger(trigger))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> reading(null).isApproachingWateringTrigger(trigger))
                .isInstanceOf(InvariantViolationException.class);
    }
}
