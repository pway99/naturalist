package com.naturalist.arachnids;

import com.naturalist.data.FileName;
import com.naturalist.observation.OrganismImage;
import org.junit.jupiter.api.BeforeEach;

import java.time.Instant;

class ArachnidImageRepositoryMockTest implements ArachnidImageRepositoryTest {
    /**
     * The seed holds one record for this rank and the contract needs two known entities, so a
     * clearly test-only second one is inserted per test. It never appears in a seed file.
     */
    @BeforeEach
    void insertTestOnlySecondEntity() {
        db.getNamed(ArachnidImageTestEntitySource.class).insert(new OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>(TestArachnidsIdentifiers.TestOnly.image, TestArachnidsIdentifiers.ArachnidOrders.Araneae.name, Instant.parse("2026-07-01T00:00:00Z"), FileName.of("test-only.jpg"), null));
    }

    @Override
    public ArachnidRepository.ImageRepository repository() {
        return new ArachnidImageRepositoryMock(db);
    }
}
