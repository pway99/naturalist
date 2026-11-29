package com.naturalist.account;

import com.naturalist.RandomValue;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The behavioral contract ({@link AccountRepositoryTest}) re-run against real Postgres.
 * Requires the standing DB to be seeded (apps/test-db-seeder); each test runs in a
 * transaction the extension rolls back. `source()` (inherited) is the in-memory JSON oracle.
 */
class AccountEntityRepositoryRdbmsIT implements AccountRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public AccountRepository.AccountEntityRepository repository() {
        return new AccountEntityRepositoryRdbms(rdbms.mapper(AccountMapper.class));
    }

    @Override
    public AccountRepository.VerificationTokenRepository tokenRepository() {
        return new EmailVerificationTokenRepositoryRdbms(rdbms.mapper(EmailVerificationTokenMapper.class));
    }

    /**
     * {@code password_hash} holds a hash at {@link Account#MAX_PASSWORD_HASH_LENGTH}: the DDL width is at
     * least the width the entity publishes. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_passwordHashAtTheMaximumLength_readsBack() {
        Account widest = newEntity().withPasswordHash(atLength(Account.MAX_PASSWORD_HASH_LENGTH));

        repository().insert(widest);

        assertThat(repository().getByName(widest.name())).contains(widest);
    }

    /** A unique value of exactly {@code length} characters. */
    private static String atLength(Integer length) {
        String unique = RandomValue.string();
        return unique + "a".repeat(length - unique.length());
    }
}
