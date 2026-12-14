package com.naturalist.ecology.journal;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link EcologySightingPhotoRepositoryTest} behavioral contract re-run against real Postgres. Requires the seeded standing DB; each test
 * rolls back.
 */
class EcologySightingPhotoEntityRepositoryRdbmsIT implements EcologySightingPhotoRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public JournalRepository.SightingPhotoRepository repository() {
        ParticipantRefCodec codec = new EcologyParticipantRefCodecMock();
        return new EcologySightingPhotoEntityRepositoryRdbms(rdbms.mapper(EcologySightingPhotoMapper.class),
                new EcologySightingPhotoTransaction(rdbms.mapper(EcologySightingPhotoMapper.class), codec), codec);
    }
}
