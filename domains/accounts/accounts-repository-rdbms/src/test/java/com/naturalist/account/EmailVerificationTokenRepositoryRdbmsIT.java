package com.naturalist.account;

import com.naturalist.RandomValue;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The behavioral contract ({@link EmailVerificationTokenRepositoryTest}) re-run against real
 * Postgres. Requires the standing DB to be seeded (apps/test-db-seeder); each test runs in a
 * transaction the extension rolls back. `source()` (inherited) is the in-memory JSON oracle.
 *
 * <p>The shared contract's default {@code newEntity()}/{@code ghostEntity()} reference the
 * seeded {@code acct-018f3a2e9b71} account, so no override is needed here — the {@code account}
 * FK resolves against the real {@code account} table the same way it does against the mock.
 */
class EmailVerificationTokenRepositoryRdbmsIT implements EmailVerificationTokenRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public AccountRepository.VerificationTokenRepository repository() {
        return new EmailVerificationTokenRepositoryRdbms(rdbms.mapper(EmailVerificationTokenMapper.class));
    }

    /**
     * {@code token_hash} holds a hash at {@link EmailVerificationToken#MAX_TOKEN_HASH_LENGTH}: the DDL
     * width is at least the width the entity publishes. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_tokenHashAtTheMaximumLength_readsBack() {
        EmailVerificationToken template = newEntity();
        EmailVerificationToken widest = new EmailVerificationToken(
                template.id(),
                template.account(),
                atLength(EmailVerificationToken.MAX_TOKEN_HASH_LENGTH),
                template.purpose(),
                template.expiresAt(),
                template.consumedAt());

        repository().insert(widest);

        assertThat(repository().getByName(widest.id())).contains(widest);
    }

    /** A unique value of exactly {@code length} characters. */
    private static String atLength(Integer length) {
        String unique = RandomValue.string();
        return unique + "a".repeat(length - unique.length());
    }
}
