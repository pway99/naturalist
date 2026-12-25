package com.naturalist.zone;

import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SunExposureTest {

    private static final Observer observer = Observer.forClass(SunExposureTest.class);

    @Test
    void aKnownCategoryAndTheHoursOfADay_areValid() {
        assertThat(violations(new SunExposure(SunExposureCategory.values()[0], 0, false))).isEmpty();
        assertThat(violations(new SunExposure(SunExposureCategory.values()[0], 24, true))).isEmpty();
    }

    @Test
    void noCategory_orMoreHoursThanADayHas_isNotValid() {
        assertThat(violations(new SunExposure(null, 25, false)))
                .containsExactlyInAnyOrder(".sunExposure.category", ".sunExposure.estimatedDailyHours");
    }

    private static Set<String> violations(SunExposure sunExposure) {
        MethodObserver methodObserver = observer.forMethod("violations");
        return methodObserver.observable(sunExposure, "sunExposure")
                .violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
