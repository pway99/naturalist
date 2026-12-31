package com.naturalist.observation;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.ScientificName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdentificationTest {

    private static final Observer observer = Observer.forClass(IdentificationTest.class);

    @Test
    void validWhenConfidenceInRangeAndEvidencePresent() {
        Identification id = new Identification(0.9, "wing venation",
                List.of(new Identification.Candidate(ScientificName.of("Danaus plexippus"), null, 0.1)));

        assertThat(id.confidence()).isEqualTo(0.9);
        assertThat(id.evidence()).isEqualTo("wing venation");
        assertThat(id.alternatives()).hasSize(1);
    }

    @Test
    void outOfRangeConfidenceViolatesInvariant() {
        MethodObserver methodObserver = observer.forMethod("outOfRangeConfidenceViolatesInvariant");
        Identification id = new Identification(1.5, "wing venation", List.of());

        assertThatThrownBy(() -> methodObserver.observable(id, "id").throwWhenInvalid())
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void runnerUpWithoutConfidenceIsValid() {
        MethodObserver methodObserver = observer.forMethod("runnerUpWithoutConfidenceIsValid");
        Identification.Candidate candidate = new Identification.Candidate(ScientificName.of("Danaus gilippus"), null, null);

        assertThat(methodObserver.observable(candidate, "candidate").isNotValid()).isFalse();
    }

    @Test
    void runnerUpWithOutOfRangeConfidenceViolatesInvariant() {
        MethodObserver methodObserver = observer.forMethod("runnerUpWithOutOfRangeConfidenceViolatesInvariant");
        Identification.Candidate candidate = new Identification.Candidate(ScientificName.of("Danaus gilippus"), null, 1.2);

        assertThatThrownBy(() -> methodObserver.observable(candidate, "candidate").throwWhenInvalid())
                .isInstanceOf(InvariantViolationException.class);
    }
}
