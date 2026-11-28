package com.naturalist.plants;

import com.naturalist.observation.Identification;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlantObservationCandidateDboTest {

    private static final String OBSERVATION_ID = "019a0000-0000-7000-8000-000000000001";

    @Test
    void anUnscoredCandidateRoundTripsWithANullConfidenceAndCountsNothing() {
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            Identification.Candidate unscored = new Identification.Candidate("Salvia apiana", null, null);

            Identification.Candidate read = PlantObservationCandidateDbo.from(OBSERVATION_ID, 0, unscored).toCandidate();

            assertThat(read).isEqualTo(unscored);
            assertThat(meters.find("naturalist.invariant.check").tag("outcome", "violated").counters())
                    .filteredOn(c -> c.getId().getTag("name").startsWith("PlantObservationCandidateDbo."))
                    .allSatisfy(c -> assertThat(c.count()).isZero());
        } finally {
            Metrics.removeRegistry(meters);
        }
    }

    @Test
    void aStoredConfidenceOutsideZeroToOneIsCountedAndHandedOn() {
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            PlantObservationCandidateDbo row = PlantObservationCandidateDbo.from(OBSERVATION_ID, 0,
                    new Identification.Candidate("Salvia apiana", null, 0.5));
            row.confidence = 1.5;

            Identification.Candidate read = row.toCandidate();

            assertThat(read.confidence()).isEqualTo(1.5);
            Counter violated = meters.find("naturalist.invariant.check")
                    .tag("name", "PlantObservationCandidateDbo.toCandidate.row.confidence")
                    .tag("outcome", "violated")
                    .counter();
            assertThat(violated).isNotNull();
            assertThat(violated.count()).isEqualTo(1.0);
        } finally {
            Metrics.removeRegistry(meters);
        }
    }
}
