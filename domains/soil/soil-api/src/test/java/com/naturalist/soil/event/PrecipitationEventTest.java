package com.naturalist.soil.event;

import com.naturalist.measurements.PrecipitationInches;
import com.naturalist.weather.PrecipitationEventId;
import com.naturalist.zone.ZoneId;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The weather event a copy came from may be missing; one that is given is a valid id. */
class PrecipitationEventTest {

    private static final Observer observer = Observer.forClass(PrecipitationEventTest.class);
    private static final UUID VERSION_4 = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e");

    @Test
    void noWeatherEvent_isValid() {
        MethodObserver methodObserver = observer.forMethod("noWeatherEvent_isValid");

        InvariantObservation result = methodObserver.observable(event(null), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void weatherEvent_isValid() {
        MethodObserver methodObserver = observer.forMethod("weatherEvent_isValid");

        InvariantObservation result = methodObserver.observable(event(PrecipitationEventId.create()), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void weatherEventIdOfAnotherVersion_isRefused() {
        MethodObserver methodObserver = observer.forMethod("weatherEventIdOfAnotherVersion_isRefused");

        InvariantObservation result = methodObserver.observable(event(PrecipitationEventId.of(VERSION_4)), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.weatherEventName");
    }

    private static PrecipitationEvent event(PrecipitationEventId weatherEvent) {
        return new PrecipitationEvent(SoilPrecipitationEventId.create(), ZoneId.create(), null, LocalDate.of(2026, 4, 7),
                LocalDate.of(2026, 4, 9), PrecipitationInches.of(new BigDecimal("1.5")), Duration.ofHours(20),
                new BigDecimal("0.2"), weatherEvent, null);
    }
}
