package com.naturalist.authority.eol.traits;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link EolInheritedTraitRepositoryTest} behavioral contract re-run against real Postgres, in schema
 * {@code eol_traits}. Requires the standing DB seeded with {@code --only eol}; each test rolls back.
 */
class EolInheritedTraitEntityRepositoryRdbmsIT implements EolInheritedTraitRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public EolTraitRepository.InheritedTraitRepository repository() {
        return new EolInheritedTraitEntityRepositoryRdbms(rdbms.mapper(EolInheritedTraitMapper.class));
    }
}
