package com.naturalist.arachnids;

import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismObservation;
import org.junit.jupiter.api.BeforeEach;

import java.time.Instant;

class ArachnidObservationRepositoryMockTest implements ArachnidObservationRepositoryTest {
    /**
     * The seed holds one record for this rank and the contract needs two known entities, so a
     * clearly test-only second one is inserted per test. It never appears in a seed file.
     */
    @BeforeEach
    void insertTestOnlySecondEntity() {
        db.getNamed(ArachnidObservationTestEntitySource.class).insert(new OrganismObservation<ArachnidObservationId, ArachnidRankName>(TestArachnidsIdentifiers.TestOnly.observation, NaturalistName.of("patrick-way"), TestArachnidsIdentifiers.Species.MisumessusOblongus.name, Instant.parse("2026-07-01T00:00:00Z"), "test-only", null, null, null));
    }

    @Override
    public ArachnidRepository.ObservationRepository repository() {
        return new ArachnidObservationRepositoryMock(db);
    }
}
