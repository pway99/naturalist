package com.naturalist.vertebrates;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link VertebrateImageRepositoryTest} behavioral contract re-run against real Postgres — covers the
 * surrogate-UUID key, the flat polymorphic parent-rank reference, the optional observation FK, and the
 * getByParentName lookup. Requires the seeded standing DB; each test rolls back.
 */
class VertebrateImageEntityRepositoryRdbmsIT implements VertebrateImageRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    /** Into the source the contract reads its expectations from, and into Postgres inside the rolled-back transaction. */
    @BeforeEach
    void insertTheTestOnlyOnes() {
        VertebrateTestOnlyPhotos.images().forEach(entity -> {
            db.getNamed(VertebrateImageTestEntitySource.class).insert(entity);
            repository().insert(entity);
        });
    }

    @Override
    public VertebrateRepository.ImageRepository repository() {
        return new VertebrateImageEntityRepositoryRdbms(rdbms.mapper(VertebrateImageMapper.class));
    }
}
