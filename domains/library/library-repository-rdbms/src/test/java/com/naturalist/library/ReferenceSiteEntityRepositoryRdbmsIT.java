package com.naturalist.library;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link ReferenceSiteEntityRepositoryTest} behavioral contract re-run against real Postgres. Requires the seeded
 * standing DB; each test rolls back.
 */
class ReferenceSiteEntityRepositoryRdbmsIT implements ReferenceSiteEntityRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public ReferenceSiteRepository repository() {
        return new ReferenceSiteEntityRepositoryRdbms(rdbms.mapper(ReferenceSiteMapper.class));
    }
}
