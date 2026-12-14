package com.naturalist.ecology.journal;

import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

/**
 * The {@link EcologySightingRepositoryTest} behavioral contract re-run against real Postgres. Requires the seeded standing DB; each test
 * rolls back.
 */
class EcologySightingEntityRepositoryRdbmsIT implements EcologySightingRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public JournalRepository.SightingRepository repository() {
        ParticipantRefCodec codec = new EcologyParticipantRefCodecMock();
        return new EcologySightingEntityRepositoryRdbms(rdbms.mapper(EcologySightingMapper.class),
                new EcologySightingTransaction(rdbms.mapper(EcologySightingMapper.class), codec), codec);
    }

    /** The photos live in Postgres here, so they go through the photo repository, not the in-memory source. */
    @Override
    public void deletePhotos(Set<SightingPhotoId> photos) {
        ParticipantRefCodec codec = new EcologyParticipantRefCodecMock();
        EcologySightingPhotoEntityRepositoryRdbms photoRepository = new EcologySightingPhotoEntityRepositoryRdbms(
                rdbms.mapper(EcologySightingPhotoMapper.class),
                new EcologySightingPhotoTransaction(rdbms.mapper(EcologySightingPhotoMapper.class), codec), codec);
        photos.forEach(photoRepository::delete);
    }

    /** The stories live in Postgres here, so they are read through the story repository. */
    @Override
    public List<Story> allStories() {
        return new EcologyStoryEntityRepositoryRdbms(rdbms.mapper(EcologyStoryMapper.class),
                new EcologyStoryTransaction(rdbms.mapper(EcologyStoryMapper.class)))
                .getPage(PageRequest.first(100)).content();
    }
}
