package com.naturalist.ecology.log;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link EcologyStakeoutFindRepositoryTest} behavioral contract re-run against real Postgres. Requires the seeded
 * standing DB; each test rolls back.
 */
class EcologyStakeoutFindEntityRepositoryRdbmsIT implements EcologyStakeoutFindRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public LogRepository.StakeoutFindRepository repository() {
        return new EcologyStakeoutFindEntityRepositoryRdbms(rdbms.mapper(EcologyStakeoutFindMapper.class),
                new EcologyParticipantRefCodecMock());
    }
}
