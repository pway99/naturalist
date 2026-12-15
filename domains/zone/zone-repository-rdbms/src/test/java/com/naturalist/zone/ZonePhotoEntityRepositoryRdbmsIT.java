package com.naturalist.zone;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link ZonePhotoRepositoryTest} behavioral contract re-run against real Postgres: the zone foreign key, the
 * ordered {@code getByZone} and the delete. Requires the seeded standing DB; each test rolls back.
 */
class ZonePhotoEntityRepositoryRdbmsIT implements ZonePhotoRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public ZoneRepository.PhotoRepository repository() {
        return new ZonePhotoEntityRepositoryRdbms(rdbms.mapper(ZonePhotoMapper.class));
    }
}
