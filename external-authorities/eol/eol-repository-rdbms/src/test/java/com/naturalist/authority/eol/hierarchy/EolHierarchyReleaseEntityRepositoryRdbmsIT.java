package com.naturalist.authority.eol.hierarchy;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

/**
 * The {@link EolHierarchyReleaseRepositoryTest} behavioral contract re-run against real Postgres, in schema
 * {@code eol_hierarchy}. Requires the standing DB seeded with {@code --only eol}; each test rolls back.
 */
class EolHierarchyReleaseEntityRepositoryRdbmsIT implements EolHierarchyReleaseRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public EolHierarchyRepository.ReleaseRepository repository() {
        return new EolHierarchyReleaseEntityRepositoryRdbms(rdbms.mapper(EolHierarchyReleaseMapper.class));
    }

    /**
     * The contract adds an older release to the in-memory source only, to have two known names. The standing
     * database holds the one real release, so the older one is written to it here, inside the test's rolled-back
     * transaction.
     */
    @Override
    public List<EolReleaseName> knownEntityNames() {
        List<EolReleaseName> names = EolHierarchyReleaseRepositoryTest.super.knownEntityNames();
        EolHierarchyRelease older = EolHierarchyReleaseRepositoryTest.olderRelease();
        if (repository().getByName(older.name()).isEmpty()) {
            repository().insert(older);
        }
        return names;
    }
}
