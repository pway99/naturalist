package com.naturalist.vertebrates;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link VertebrateObservationRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the surrogate-UUID key, the flat polymorphic subject, the nullable identification column group with
 * its candidate child table. Requires the
 * seeded standing DB; each test rolls back.
 */
class VertebrateObservationEntityRepositoryRdbmsIT implements VertebrateObservationRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    /** Into the source the contract reads its expectations from, and into Postgres inside the rolled-back transaction. */
    @BeforeEach
    void insertTheTestOnlyOnes() {
        VertebrateTestOnlyPhotos.observations().forEach(entity -> {
            db.getNamed(VertebrateObservationTestEntitySource.class).insert(entity);
            repository().insert(entity);
        });
    }

    @Override
    public VertebrateRepository.ObservationRepository repository() {
        return new VertebrateObservationEntityRepositoryRdbms(rdbms.mapper(VertebrateObservationMapper.class),
                new VertebrateObservationTransaction(rdbms.mapper(VertebrateObservationMapper.class)));
    }
}
