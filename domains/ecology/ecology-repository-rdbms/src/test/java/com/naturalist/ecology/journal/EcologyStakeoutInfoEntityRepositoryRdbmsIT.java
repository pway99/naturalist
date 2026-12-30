package com.naturalist.ecology.journal;

import com.naturalist.data.PageRequest;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

/**
 * The {@link EcologyStakeoutInfoRepositoryTest} behavioral contract re-run against real Postgres. Requires the seeded standing DB; each test
 * rolls back.
 */
class EcologyStakeoutInfoEntityRepositoryRdbmsIT implements EcologyStakeoutInfoRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public JournalRepository.StakeoutInfoRepository repository() {
        return new EcologyStakeoutInfoEntityRepositoryRdbms(rdbms.mapper(EcologyStakeoutInfoMapper.class),
                new EcologyParticipantRefCodecMock());
    }

    /** The finds live in Postgres here, so they are deleted through the find repository. */
    @Override
    public void deleteFinds(StakeoutId stakeout) {
        new EcologyStakeoutFindEntityRepositoryRdbms(rdbms.mapper(EcologyStakeoutFindMapper.class),
                new EcologyParticipantRefCodecMock()).deleteByStakeout(stakeout);
    }

    /** The finds live in Postgres here, so one is inserted through the find repository. */
    @Override
    public void insertFind(StakeoutFind find) {
        new EcologyStakeoutFindEntityRepositoryRdbms(rdbms.mapper(EcologyStakeoutFindMapper.class),
                new EcologyParticipantRefCodecMock()).insert(find);
    }

    /** The stories live in Postgres here, so they are read through the story repository. */
    @Override
    public List<Story> allStories() {
        return new EcologyStoryEntityRepositoryRdbms(rdbms.mapper(EcologyStoryMapper.class),
                new EcologyStoryTransaction(rdbms.mapper(EcologyStoryMapper.class)))
                .getPage(PageRequest.first(100)).content();
    }
}
