package com.naturalist.ecology.log;

import com.naturalist.data.PageRequest;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

/**
 * The {@link EcologyWatchRepositoryTest} behavioral contract re-run against real Postgres. Requires the seeded standing DB; each test
 * rolls back.
 */
class EcologyWatchEntityRepositoryRdbmsIT implements EcologyWatchRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public LogRepository.WatchRepository repository() {
        ParticipantRefCodec codec = new EcologyParticipantRefCodecMock();
        return new EcologyWatchEntityRepositoryRdbms(rdbms.mapper(EcologyWatchMapper.class),
                new EcologyWatchTransaction(rdbms.mapper(EcologyWatchMapper.class), codec), codec);
    }

    /** The stories live in Postgres here, so they are read through the story repository. */
    @Override
    public List<Story> allStories() {
        return new EcologyStoryEntityRepositoryRdbms(rdbms.mapper(EcologyStoryMapper.class),
                new EcologyStoryTransaction(rdbms.mapper(EcologyStoryMapper.class)))
                .getPage(PageRequest.first(100)).content();
    }
}
