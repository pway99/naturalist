package com.naturalist.arachnids;

import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;

/**
 * The {@link ArachnidObservationRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the surrogate-UUID key, the flat polymorphic subject, the nullable identification column group with
 * its candidate child table. Requires the
 * seeded standing DB; each test rolls back.
 */
class ArachnidObservationEntityRepositoryRdbmsIT implements ArachnidObservationRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    /**
     * The seed holds one record for this rank and the contract needs two known entities, so a
     * clearly test-only second one is inserted per test — into the mock source the contract reads
     * its expectations from and into Postgres, inside the extension's rolled-back transaction. It
     * never appears in a seed file and is never committed.
     */
    @BeforeEach
    void insertTestOnlySecondEntity() {
        OrganismObservation<ArachnidObservationId, ArachnidRankName> entity = new OrganismObservation<ArachnidObservationId, ArachnidRankName>(TestArachnidsIdentifiers.TestOnly.observation, NaturalistName.of("patrick-way"), TestArachnidsIdentifiers.Species.MisumessusOblongus.name, Instant.parse("2026-07-01T00:00:00Z"), "test-only", null, null, null);
        db.getNamed(ArachnidObservationTestEntitySource.class).insert(entity);
        repository().insert(entity);
    }

    @Override
    public ArachnidRepository.ObservationRepository repository() {
        return new ArachnidObservationEntityRepositoryRdbms(rdbms.mapper(ArachnidObservationMapper.class),
                new ArachnidObservationTransaction(rdbms.mapper(ArachnidObservationMapper.class)));
    }
}
