package com.naturalist.photos;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link PhotoRepositoryTest} behavioral contract re-run against real Postgres: an ownerless public photo, publish
 * by update, and the delete. Requires the seeded standing DB (the {@code photo} table and the {@code photos.json}
 * rows); each test rolls back.
 */
class PhotoEntityRepositoryRdbmsIT implements PhotoRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public PhotoRepository repository() {
        return new PhotoEntityRepositoryRdbms(rdbms.mapper(PhotoMapper.class));
    }
}
