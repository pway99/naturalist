package com.naturalist.ecology.journal;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link EcologyStoryRepositoryTest} behavioral contract re-run against real Postgres. Requires the seeded standing DB; each test
 * rolls back.
 */
class EcologyStoryEntityRepositoryRdbmsIT implements EcologyStoryRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public JournalRepository.StoryRepository repository() {
        return new EcologyStoryEntityRepositoryRdbms(rdbms.mapper(EcologyStoryMapper.class),
                new EcologyStoryTransaction(rdbms.mapper(EcologyStoryMapper.class)));
    }
}
