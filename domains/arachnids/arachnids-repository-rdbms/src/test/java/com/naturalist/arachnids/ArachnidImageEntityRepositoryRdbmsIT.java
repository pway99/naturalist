package com.naturalist.arachnids;

import com.naturalist.data.FileName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;

/**
 * The {@link ArachnidImageRepositoryTest} behavioral contract re-run against real Postgres — covers the
 * surrogate-UUID key, the flat polymorphic parent-rank reference, the optional observation FK, and the
 * getByParentName lookup. Requires the seeded standing DB; each test rolls back.
 */
class ArachnidImageEntityRepositoryRdbmsIT implements ArachnidImageRepositoryTest {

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
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> entity = new OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>(TestArachnidsIdentifiers.TestOnly.image, TestArachnidsIdentifiers.ArachnidOrders.Araneae.name, Instant.parse("2026-07-01T00:00:00Z"), FileName.of("test-only.jpg"), null);
        db.getNamed(ArachnidImageTestEntitySource.class).insert(entity);
        repository().insert(entity);
    }

    @Override
    public ArachnidRepository.ImageRepository repository() {
        return new ArachnidImageEntityRepositoryRdbms(rdbms.mapper(ArachnidImageMapper.class));
    }
}
