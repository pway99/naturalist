package com.naturalist.ecology.journal;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link EcologyPendingIdentificationRepositoryTest} behavioral contract re-run against real Postgres. Requires the
 * seeded standing DB, which holds no pending identifications (a worker would claim them): each test inserts the
 * fixtures itself, in its own transaction, and rolls back.
 */
class EcologyPendingIdentificationEntityRepositoryRdbmsIT implements EcologyPendingIdentificationRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @BeforeEach
    void insertTheFixtures() {
        source().entityStream().forEach(repository()::insert);
    }

    @Override
    public JournalRepository.PendingIdentificationRepository repository() {
        return new EcologyPendingIdentificationEntityRepositoryRdbms(
                rdbms.mapper(EcologyPendingIdentificationMapper.class), new EcologyParticipantRefCodecMock());
    }
}
