package com.naturalist.naturalist;

import com.naturalist.account.AccountName;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The behavioral contract ({@link NaturalistEntityRepositoryTest}) re-run against real
 * Postgres. Requires the standing DB to be seeded (apps/test-db-seeder); each test runs in a
 * transaction the extension rolls back. `source()` (inherited) is the in-memory JSON oracle.
 */
class NaturalistEntityRepositoryRdbmsIT implements NaturalistEntityRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public NaturalistRepository.NaturalistEntityRepository repository() {
        return new NaturalistEntityRepositoryRdbms(rdbms.mapper(NaturalistMapper.class));
    }

    /**
     * Postgres enforces {@code public_handle} uniqueness on update too; the repository
     * translates it as it does on insert. Runs in the extension's rolled-back transaction.
     */
    @Test
    void update_ontoATakenPublicHandle_throwsPrimaryKeyConstraint() {
        Naturalist first = repository().getByAccount(AccountName.of("acct-018f3a2e9b71")).orElseThrow();
        Naturalist second = repository().getByAccount(AccountName.of("acct-018f3a2ec4d2")).orElseThrow();

        assertThatThrownBy(() -> repository().update(first.withPublicHandle(second.publicHandle())))
                .isInstanceOf(PrimaryKeyConstraintException.class);
    }
}
