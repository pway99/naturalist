package com.naturalist.account;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Write port for accounts. Passwords arrive already-encoded (the app's {@code PasswordEncoder}) —
 * this port never sees a plaintext password. Raw verification / reset tokens are returned exactly
 * once for the caller to email; only their hashes are stored.
 */
public interface AccountCommand {

    /** The outcome of {@link #register}: the minted account handle, and the raw token to email. */
    record Registration(AccountName account, String rawToken) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .entityName(account, "account")
                    .notBlank(rawToken, "rawToken");
        }
    }

    /**
     * Creates an unverified {@code BROWSE_ONLY}, {@code ACTIVE} account and mints its
     * email-verification token (24-hour TTL). Returns the minted {@link AccountName} and the raw
     * token for the emailed link. Throws {@link DuplicateEmailException} if the email is already
     * registered; {@code InvariantViolationException} if the email is malformed or the password
     * hash is blank.
     */
    Registration register(String email, String passwordHash);

    /**
     * Redeems an email-verification token: marks it consumed, sets {@code emailVerified}, and —
     * under a self-serve {@link AccountPolicy} — grants VISION. Throws {@link InvalidTokenException}
     * if the token is unknown, expired, already used, or of the wrong purpose.
     */
    void verifyEmail(String rawToken);

    /** Grants VISION access to an account (the request-mode admin path). */
    void grantVision(AccountName account);

    /** Revokes VISION access, returning the account to BROWSE_ONLY. */
    void revokeVision(AccountName account);

    /**
     * The abuse ban switch: sets {@link AccountStatus#SUSPENDED}. A suspended account cannot
     * log in ({@code accountNonLocked = false} at the console boundary) and cannot redeem a
     * verification or reset token. Throws {@link AccountNotFoundException} for an unknown
     * account, or one whose stored record fails its invariants. Existing sessions are not ended here — that is the console's concern.
     */
    void suspend(AccountName account);

    /** Lifts a suspension: sets {@link AccountStatus#ACTIVE}. Throws {@link AccountNotFoundException}. */
    void reinstate(AccountName account);

    /**
     * Mints a password-reset token if the email belongs to an account, returning the raw token to
     * email. Returns {@link Optional#empty()} when no account matches — the caller responds
     * identically either way, so the response cannot be used to enumerate registered emails.
     */
    Optional<String> beginPasswordReset(String email);

    /**
     * Redeems a password-reset token and sets the new (already-encoded) password hash. Throws
     * {@link InvalidTokenException} if the token is unknown, expired, already used, or not a
     * reset token.
     *
     * @return the reset account's email, which is its login, so the caller can end that login's
     *         live sessions: a password reset must not leave the old password's sessions open
     */
    String resetPassword(String rawToken, String newPasswordHash);

    /**
     * Deletes up to {@code limit} registrations that lapsed unverified: accounts never verified,
     * still {@code BROWSE_ONLY} and {@code ACTIVE}, whose every email-verification token has
     * expired (24 hours after registration). Each account's tokens are deleted first, then the
     * account, which frees its email address for its real owner. A verified account is never
     * deleted. Returns the names actually deleted, so the caller can remove what other domains
     * hold against them (the linked {@code Naturalist}). Throws {@code InvariantViolationException}
     * unless {@code 1 <= limit <= PageRequest.MAX_PAGE_SIZE}.
     */
    Set<AccountName> purgeLapsedRegistrations(Integer limit);
}
