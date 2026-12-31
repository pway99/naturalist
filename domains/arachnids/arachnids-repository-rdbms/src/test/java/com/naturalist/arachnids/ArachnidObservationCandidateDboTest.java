package com.naturalist.arachnids;

import com.naturalist.taxonomy.ScientificName;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.observation.Identification;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

class ArachnidObservationCandidateDboTest {

    private static final String OBSERVATION_ID = "019a0000-0000-7000-8000-000000000001";

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void anUnscoredCandidateRoundTripsWithANullConfidenceAndCountsNothing() {
        Identification.Candidate unscored = new Identification.Candidate(ScientificName.of("Salvia apiana"), null, null);

        Identification.Candidate read = ArachnidObservationCandidateDbo.from(OBSERVATION_ID, 0, unscored).toCandidate();

        assertThat(read).isEqualTo(unscored);
        assertThat(counts.violationsUnder("ArachnidObservationCandidateDbo")).isEmpty();
    }

    @Test
    void aStoredConfidenceOutsideZeroToOneIsCountedAndHandedOn() {
        ArachnidObservationCandidateDbo row = ArachnidObservationCandidateDbo.from(OBSERVATION_ID, 0,
                new Identification.Candidate(ScientificName.of("Salvia apiana"), null, 0.5));
        row.confidence = 1.5;

        Identification.Candidate read = row.toCandidate();

        assertThat(read.confidence()).isEqualTo(1.5);
        assertThat(counts.violations("ArachnidObservationCandidateDbo.toCandidate.row.confidence")).hasSize(1);
    }
}
