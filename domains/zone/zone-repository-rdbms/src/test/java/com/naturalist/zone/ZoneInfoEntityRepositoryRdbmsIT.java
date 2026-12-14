package com.naturalist.zone;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link ZoneInfoRepositoryTest} behavioral contract re-run against real Postgres. Requires the
 * seeded standing DB; each test rolls back.
 */
class ZoneInfoEntityRepositoryRdbmsIT implements ZoneInfoRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public ZoneRepository.InfoRepository repository() {
        return new ZoneInfoEntityRepositoryRdbms(rdbms.mapper(ZoneInfoMapper.class));
    }
}
