package com.naturalist.ecology.journal;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link EcologyPendingIdentificationRepositoryTest} behavioral contract re-run against real Postgres. Requires the
 * seeded standing DB; each test rolls back.
 */
class EcologyPendingIdentificationEntityRepositoryRdbmsIT implements EcologyPendingIdentificationRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public JournalRepository.PendingIdentificationRepository repository() {
        return new EcologyPendingIdentificationEntityRepositoryRdbms(
                rdbms.mapper(EcologyPendingIdentificationMapper.class), new EcologyParticipantRefCodecMock());
    }
}
