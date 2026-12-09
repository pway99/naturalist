package com.naturalist.authority.eol.traits;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link EolTraitMetadataRepositoryTest} behavioral contract re-run against real Postgres, in schema
 * {@code eol_traits}. Requires the standing DB seeded with {@code --only eol}; each test rolls back.
 */
class EolTraitMetadataEntityRepositoryRdbmsIT implements EolTraitMetadataRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public EolTraitRepository.MetadataRepository repository() {
        return new EolTraitMetadataEntityRepositoryRdbms(rdbms.mapper(EolTraitMetadataMapper.class),
                rdbms.mapper(EolTraitTextMapper.class));
    }
}
