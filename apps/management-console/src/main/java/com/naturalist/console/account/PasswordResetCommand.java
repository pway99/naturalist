package com.naturalist.console.account;

import com.naturalist.account.AccountCommand;
import com.naturalist.ddd.EmailAddress;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.RateLimitExceededException;
import com.naturalist.resilience.RateLimiter;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Resilient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;

/**
 * Password reset composed at the app root: the rate limits, the password rules and the encoding
 * that the account port, which only ever sees a hash, cannot own. Mirrors
 * {@link RegistrationTransaction}: rate limits first, before any validation or BCrypt work,
 * then observed argument constraints that throw before anything is written.
 *
 * <p>A refused password leaves the reset token usable: validation runs before the token is
 * redeemed. The client key is neither logged nor tagged.
 */
@Component
@Resilient(name = PasswordResetCommand.RATE_STRATEGY)
class PasswordResetCommand {

    /** Global ceiling (see {@code ResilienceConfiguration}): a reset request emails only an address
     *  that already has an account, so the bound protects a known account holder's inbox from
     *  mail-bombing. */
    static final String RATE_STRATEGY = "auth.reset";

    /** Per-client ceiling, spent before the global one so one script never drains the shared budget. */
    static final String CLIENT_RATE_STRATEGY = "auth.reset.client";

    /** Global ceiling on redeeming a token (see {@code ResilienceConfiguration}): a redeem sends no
     *  mail, so it is sized like login, to bound BCrypt work, and kept apart from the request
     *  budget so junk-token posts cannot deny everyone the mail that starts a recovery. */
    static final String REDEEM_RATE_STRATEGY = "auth.reset.redeem";

    /** Per-client ceiling on redeeming a token, spent before the global one. */
    static final String REDEEM_CLIENT_RATE_STRATEGY = "auth.reset.redeem.client";

    /** ALWAYS: password reset is an attack surface — the valid rows are the baseline a burst stands out against. */
    private static final Observer observer =
            Observer.forClass(PasswordResetCommand.class, Observer.MonitoringMode.ALWAYS);
    private final AccountCommand accountCommand;
    private final PasswordEncoder passwordEncoder;
    private final RateLimiter resets;
    private final RateLimiter resetsPerClient;
    private final RateLimiter redeems;
    private final RateLimiter redeemsPerClient;

    PasswordResetCommand(AccountCommand accountCommand, PasswordEncoder passwordEncoder, Resilience resilience) {
        this.accountCommand = Objects.requireNonNull(accountCommand, "accountCommand");
        this.passwordEncoder = Objects.requireNonNull(passwordEncoder, "passwordEncoder");
        Objects.requireNonNull(resilience, "resilience");
        this.resets = resilience.rateLimiter(RATE_STRATEGY);
        this.resetsPerClient = resilience.rateLimiter(CLIENT_RATE_STRATEGY);
        this.redeems = resilience.rateLimiter(REDEEM_RATE_STRATEGY);
        this.redeemsPerClient = resilience.rateLimiter(REDEEM_CLIENT_RATE_STRATEGY);
    }

    /**
     * Begins a reset for {@code email}. Returns the raw token to email, or empty when no such
     * account exists (the caller answers identically either way). That includes an account the
     * lapsed-registration purge deletes between the lookup and the token's insert: the insert
     * then throws {@code EntityNotFoundException}, which escaping would answer with a 500 and
     * so tell the caller the address had a registration.
     *
     * @throws RateLimitExceededException naming the strategy that refused
     */
    Optional<String> request(String clientKey, EmailAddress email) {
        MethodObserver methodObserver = observer.forMethod("request");
        permit(methodObserver, clientKey, resetsPerClient, CLIENT_RATE_STRATEGY, resets, RATE_STRATEGY);

        methodObserver.arguments(i -> i.emailAddress(email, "email")).throwWhenInvalid();
        try {
            return accountCommand.beginPasswordReset(NamedValues.value(email));
        } catch (EntityNotFoundException vanished) {
            methodObserver.noticeError("beginPasswordReset", vanished, Handling.SWALLOWED);
            return Optional.empty();
        }
    }

    /**
     * Redeems {@code rawToken} and sets the new password. Returns the reset account's login
     * email so the caller can end that login's live sessions. Throws
     * {@code InvariantViolationException} first for a blank token, a blank, too-short or
     * too-long password, or a mismatched confirmation; propagates {@code InvalidTokenException}.
     */
    String reset(String clientKey, String rawToken, String rawPassword, String confirmation) {
        MethodObserver methodObserver = observer.forMethod("reset");
        permit(methodObserver, clientKey, redeemsPerClient, REDEEM_CLIENT_RATE_STRATEGY, redeems,
                REDEEM_RATE_STRATEGY);

        methodObserver.arguments(i -> i
                .notBlank(rawToken, "rawToken")
                .notBlank(rawPassword, "password")
                .whenNotNull(rawPassword, c -> c
                        .atLeast(rawPassword.length(), RegistrationTransaction.MIN_PASSWORD_LENGTH, "password.length")
                        .atMost(rawPassword.getBytes(StandardCharsets.UTF_8).length,
                                RegistrationTransaction.MAX_PASSWORD_BYTES, "password.bytes"))
                .isTrue(rawPassword != null && rawPassword.equals(confirmation), "password.confirmation"))
                .throwWhenInvalid();

        return accountCommand.resetPassword(rawToken, passwordEncoder.encode(rawPassword));
    }

    private static void permit(MethodObserver methodObserver, String clientKey,
                               RateLimiter perClient, String clientStrategy,
                               RateLimiter global, String globalStrategy) {
        methodObserver.arguments(i -> i.notBlank(clientKey, "clientKey")).throwWhenInvalid();
        boolean clientPermitted = acquirePermit(perClient.forKey(clientKey));
        boolean permitted = !clientPermitted || acquirePermit(global);
        methodObserver.state(i -> i
                .isTrue(clientPermitted, "withinClientRate")
                .isTrue(permitted, "withinRate"))
                .observe(Level.WARN);
        if (!clientPermitted) {
            throw new RateLimitExceededException("password reset rate limit exceeded for this client", clientStrategy);
        }
        if (!permitted) {
            throw new RateLimitExceededException("password reset rate limit exceeded", globalStrategy);
        }
    }

    private static boolean acquirePermit(RateLimiter limiter) {
        try {
            limiter.execute(() -> {
            });
            return true;
        } catch (RateLimitExceededException rejected) {
            return false;
        }
    }
}
