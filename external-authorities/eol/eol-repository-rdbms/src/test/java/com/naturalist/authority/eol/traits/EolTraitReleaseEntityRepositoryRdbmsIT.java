package com.naturalist.authority.eol.traits;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

/**
 * The {@link EolTraitReleaseRepositoryTest} behavioral contract re-run against real Postgres, in schema
 * {@code eol_traits}. Requires the standing DB seeded with {@code --only eol}; each test rolls back.
 */
class EolTraitReleaseEntityRepositoryRdbmsIT implements EolTraitReleaseRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public EolTraitRepository.ReleaseRepository repository() {
        return new EolTraitReleaseEntityRepositoryRdbms(rdbms.mapper(EolTraitReleaseMapper.class));
    }

    /**
     * The contract adds an older release to the in-memory source only, to have two known names. The standing
     * database holds the one real release, so the older one is written to it here, inside the test's rolled-back
     * transaction.
     */
    @Override
    public List<EolTraitReleaseName> knownEntityNames() {
        List<EolTraitReleaseName> names = EolTraitReleaseRepositoryTest.super.knownEntityNames();
        EolTraitRelease older = EolTraitReleaseRepositoryTest.olderRelease();
        if (repository().getByName(older.name()).isEmpty()) {
            repository().insert(older);
        }
        return names;
    }
}
