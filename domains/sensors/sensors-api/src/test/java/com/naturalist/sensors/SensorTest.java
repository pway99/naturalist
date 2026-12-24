package com.naturalist.sensors;

import com.naturalist.measurements.DepthInches;
import com.naturalist.zone.ZoneId;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** A sensor is moved no earlier than it was installed, and its calibration counts rise from dry to saturated. */
class SensorTest {

    private static final Observer observer = Observer.forClass(SensorTest.class);
    private static final LocalDate INSTALLED = LocalDate.of(2026, 4, 6);

    @Test
    void neitherMovedNorCalibrated_isValid() {
        MethodObserver methodObserver = observer.forMethod("neitherMovedNorCalibrated_isValid");

        InvariantObservation result = methodObserver.observable(sensor(null, null, null), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void movedOnTheDayItWasInstalled_isValid() {
        MethodObserver methodObserver = observer.forMethod("movedOnTheDayItWasInstalled_isValid");

        InvariantObservation result = methodObserver.observable(sensor(INSTALLED, null, null), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void movedBeforeItWasInstalled_isRefused() {
        MethodObserver methodObserver = observer.forMethod("movedBeforeItWasInstalled_isRefused");

        InvariantObservation result = methodObserver.observable(sensor(INSTALLED.minusDays(1), null, null), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.relocatedNotBeforeInstalled");
    }

    @Test
    void calibrated_isValid() {
        MethodObserver methodObserver = observer.forMethod("calibrated_isValid");

        InvariantObservation result = methodObserver.observable(sensor(null, 0, 500), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void negativeCounts_areRefused() {
        MethodObserver methodObserver = observer.forMethod("negativeCounts_areRefused");

        InvariantObservation result = methodObserver.observable(sensor(null, -2, -1), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.adValueAtZeroMoisture", ".subject.adValueAtSaturation");
    }

    @Test
    void saturationNotAboveZeroMoisture_isRefused() {
        MethodObserver methodObserver = observer.forMethod("saturationNotAboveZeroMoisture_isRefused");

        InvariantObservation result = methodObserver.observable(sensor(null, 70, 70), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.saturationAboveZeroMoisture");
    }

    @Test
    void oneCalibrationPoint_isValid() {
        MethodObserver methodObserver = observer.forMethod("oneCalibrationPoint_isValid");

        InvariantObservation result = methodObserver.observable(sensor(null, null, 500), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    private static Sensor sensor(LocalDate relocated, Integer adValueAtZeroMoisture, Integer adValueAtSaturation) {
        return new Sensor(SensorName.of("box1-shallow"), Sensor.SensorModel.WH51, ZoneId.create(), null,
                DepthInches.of(new BigDecimal("5.0")), INSTALLED, relocated, false, adValueAtZeroMoisture,
                adValueAtSaturation, null);
    }
}
