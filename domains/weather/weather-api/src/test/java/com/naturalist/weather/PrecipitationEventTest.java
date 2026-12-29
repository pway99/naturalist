package com.naturalist.weather;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.measurements.PrecipitationInches;
import com.naturalist.zone.ZoneId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PrecipitationEventTest {

    private final PrecipitationEvent rain = new PrecipitationEvent(PrecipitationEventId.create(), ZoneId.create(), null,
            LocalDate.parse("2026-04-04"), LocalDate.parse("2026-04-05"), PrecipitationInches.of(new BigDecimal("1.00")),
            Duration.ofHours(6), new BigDecimal("0.20"), null);

    @Test
    void estimatedVolumeGallons_isTheRainOverTheArea() {
        assertThat(rain.estimatedVolumeGallons(new BigDecimal("100"))).isEqualByComparingTo("62.3");
        assertThat(rain.estimatedVolumeGallons(BigDecimal.ZERO)).isEqualByComparingTo("0");
    }

    @Test
    void estimatedVolumeGallons_withoutAnArea_orWithANegativeOne_isRefused() {
        assertThatThrownBy(() -> rain.estimatedVolumeGallons(null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> rain.estimatedVolumeGallons(new BigDecimal("-1")))
                .isInstanceOf(InvariantViolationException.class);
    }
}
