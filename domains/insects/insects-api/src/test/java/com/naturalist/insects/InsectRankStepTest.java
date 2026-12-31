package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InsectRankStepTest {
    private static final Observer observer = Observer.forClass(InsectRankStepTest.class);

    @Test
    void genus_isValid() {
        MethodObserver methodObserver = observer.forMethod("genus_isValid");
        InsectRankStep step = new InsectRankStep("Genus", "Battus", null, "battus", false, true, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void rankedClade_cannotBeGenusOrBelow() {
        MethodObserver methodObserver = observer.forMethod("rankedClade_cannotBeGenusOrBelow");
        InsectRankStep step = new InsectRankStep("Class", "Insecta", CladeName.of("insecta"), null, true, true, List.of());

        InvariantObservation result = methodObserver.observable(step, "step");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".step.genusOrBelowIsNotClade");
    }
}
