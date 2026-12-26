package com.naturalist.naturalist;

import com.naturalist.RandomValue;
import com.naturalist.account.AccountName;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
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
                .isInstanceOf(PrimaryKeyConstraintException.class)
                .rootCause()
                .isInstanceOfSatisfying(SQLException.class,
                        refused -> assertThat(refused.getSQLState()).isEqualTo("23505"));
    }

    /**
     * Every sized column holds a value at the entity's maximum length: the DDL width is at least
     * the width {@link Naturalist} publishes. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        Naturalist widest = new Naturalist(
                NaturalistName.of(RandomValue.string()),
                AccountName.of("acct-" + RandomValue.string()),
                atLength(Naturalist.MAX_PUBLIC_HANDLE_LENGTH),
                atLength(Naturalist.MAX_GIVEN_NAME_LENGTH),
                atLength(Naturalist.MAX_FAMILY_NAME_LENGTH),
                NaturalistRole.VISITOR,
                EcologicalStage.WONDER,
                null);

        repository().insert(widest);

        assertThat(repository().getByName(widest.name())).contains(widest);
    }

    /** A unique value of exactly {@code length} characters. */
    private static String atLength(Integer length) {
        String unique = RandomValue.string();
        return unique + "a".repeat(length - unique.length());
    }
}
