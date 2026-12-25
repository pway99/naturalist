package com.naturalist.zone;

import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TreatmentTargetTest {

    private static final Observer observer = Observer.forClass(TreatmentTargetTest.class);

    @Test
    void aMissingZoneOrSubZone_isKept_asInvalid() {
        assertThat(violations(TreatmentTarget.zone(null)))
                .containsExactly(".target.zone");
        assertThat(violations(TreatmentTarget.subZone(null, null)))
                .containsExactlyInAnyOrder(".target.zone", ".target.subZoneName");
    }

    private static Set<String> violations(TreatmentTarget target) {
        MethodObserver methodObserver = observer.forMethod("violations");
        return methodObserver.observable(target, "target")
                .violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
