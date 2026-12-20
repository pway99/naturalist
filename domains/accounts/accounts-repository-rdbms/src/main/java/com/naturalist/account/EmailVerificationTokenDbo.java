package com.naturalist.account;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.function.Consumer;

// id is unwrapped to its String form (like EntityName -> String): MyBatis has no UUID type
// handler, and the ACL forbids adding one, so the mapper casts the text to uuid in SQL (::uuid).

/**
 * Persistence view of {@link EmailVerificationToken} — a surrogate-UUID {@code Entity} whose
 * reference to the owning account is the DB-enforced numeric {@code account_id}; the DBO
 * carries the account's {@code name}, which the mapper JOINs to project on read and
 * nested-selects {@code account.id} from on write — so no name is persisted on this row and
 * nothing can drift.
 */
@DboSchema(table = "email_verification_token", primaryKey = "id",
        foreignKeys = @Fk(columns = "account_id", references = "account(id)"),
        entity = EmailVerificationToken.class)
final class EmailVerificationTokenDbo implements Dbo {
    String id;             // the EmailVerificationTokenId's UUID as text; the mapper casts it to uuid (::uuid)
    String account;        // JOIN projection (read) / nested-select key (write); not a stored column
    String tokenHash;
    String purpose;
    Instant expiresAt;
    @Nullable
    Instant consumedAt;

    private static final Observer observer = Observer.forClass(EmailVerificationTokenDbo.class);

    static EmailVerificationTokenDbo from(EmailVerificationToken token) {
        observer.arguments("from", i -> i
                .namedEntity(token, "token"))
                .throwWhenInvalid();
        EmailVerificationTokenDbo d = new EmailVerificationTokenDbo();
        d.id = NamedValues.value(token.id()).toString();
        d.account = NamedValues.value(token.account());
        d.tokenHash = token.tokenHash();
        d.purpose = token.purpose().name();
        d.expiresAt = token.expiresAt();
        d.consumedAt = token.consumedAt();
        return d;
    }

    EmailVerificationToken toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new EmailVerificationToken(
                NamedValues.read(EmailVerificationTokenId.class, id),
                AccountName.of(account),
                tokenHash,
                Enums.named(TokenPurpose.class, purpose),
                expiresAt,
                consumedAt);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .isTrue(NamedValues.read(EmailVerificationTokenId.class, id) != null, "idIsUuid")
                .kebabFormat(account, "account")
                .notBlank(tokenHash, "tokenHash")
                .maxLength(tokenHash, EmailVerificationToken.MAX_TOKEN_HASH_LENGTH, "tokenHash")
                .notBlank(purpose, "purpose")
                .enumValue(purpose, TokenPurpose.class, "purpose")
                .notNull(expiresAt, "expiresAt");
    }
}
