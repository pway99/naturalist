package com.naturalist.account;

import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Plain {@code @DomainService} write command (ADR-010 style; mirrors {@code UsageCommandImpl}).
 * Time comes from an injected {@link Clock} and secrets from an injected {@link SecureTokens}, so
 * expiry and token behaviour are deterministically testable.
 *
 * <p>{@code register} and {@code verifyEmail} each write more than one entity, so both carry
 * {@link Transactional @jakarta.transaction.Transactional} — the same annotation the framework's
 * {@code Transaction} base uses. Under {@code @DomainService} the runtime adapter applies the
 * transaction manager, so the coordinated writes commit or roll back as a unit; the in-memory mock
 * is non-transactional, which is correct for unit tests. The app's {@code RegistrationTransaction}
 * remains the outer boundary that also spans the cross-domain {@code Naturalist} write.
 *
 * <h2>Observability — every decision, not just every argument</h2>
 * Accounts are the attack surface, so this command runs its {@link Observer} in
 * {@link Observer.MonitoringMode#ALWAYS}: every constraint inspected emits, valid or not. Each
 * public method obtains its {@link MethodObserver} <em>once</em> ({@code observer.forMethod})
 * and routes argument validation, every business decision and the helpers through it — the
 * method name is spelled in exactly one place, so a rename cannot leave a metric scoped to a
 * method that no longer exists. Each decision is a predicate-named constraint that refuses through
 * {@code throwWhenInvalid(() -> refusal)}, counted at {@link Level#ERROR}, with the exception the
 * port already throws — the thrown message never changes, so nothing new leaks to a caller, while the metric tags say exactly which rule
 * failed: {@code AccountCommandImpl.register.emailUnregistered} is an enumeration probe,
 * {@code …verifyEmail.tokenKnown} is token guessing, {@code …isConsumed} is a replay,
 * {@code …isExpired} is a slow user, {@code …accountKnown} is a data-integrity hole,
 * {@code …accountActive} is a suspended account trying a token. The same names with
 * {@code valid=true} are the baseline rates those anomalies stand out against. Every entity a
 * method builds is observed with {@code throwWhenInvalid()} before it is written, so an invalid
 * one is refused under this command's name instead of failing in the repository (J4).
 */
@DomainService
class AccountCommandImpl implements AccountCommand {

    private static final Duration VERIFICATION_TTL = Duration.ofHours(24);
    private static final Duration RESET_TTL = Duration.ofHours(1);

    private static final Observer observer =
            Observer.forClass(AccountCommandImpl.class, Observer.MonitoringMode.ALWAYS);

    private final AccountRepository.AccountEntityRepository accounts;
    private final AccountRepository.VerificationTokenRepository tokens;
    private final SecureTokens secureTokens;
    private final Clock clock;
    private final AccountPolicy policy;

    AccountCommandImpl(AccountRepository.AccountEntityRepository accounts,
                       AccountRepository.VerificationTokenRepository tokens,
                       SecureTokens secureTokens,
                       Clock clock,
                       AccountPolicy policy) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.secureTokens = secureTokens;
        this.clock = clock;
        this.policy = policy;
    }

    @Override
    @Transactional
    public Registration register(String email, String passwordHash) {
        MethodObserver methodObserver = observer.forMethod("register");
        methodObserver.arguments(i -> i
                .email(email, "email")
                .notBlank(passwordHash, "passwordHash"))
                .throwWhenInvalid();

        Optional<Account> existing = accounts.getByEmail(email);
        methodObserver.state(i -> i
                .isTrue(existing.isEmpty(), "emailUnregistered"))
                .throwWhenInvalid(() -> new DuplicateEmailException("email already registered"));

        AccountName name = AccountName.create();
        Account created = new Account(
                name, email, passwordHash, false, AccessLevel.BROWSE_ONLY, AccountStatus.ACTIVE);
        SecureTokens.MintedToken minted = secureTokens.mint();
        methodObserver.state(i -> i.valueObject(minted, "minted")).throwWhenInvalid();
        EmailVerificationToken verificationToken = new EmailVerificationToken(
                EmailVerificationTokenId.create(),
                name,
                minted.hash(),
                TokenPurpose.VERIFY_EMAIL,
                clock.instant().plus(VERIFICATION_TTL),
                null);
        // Both are observed before either is written, so a bad one is refused here, not in the repository.
        methodObserver
                .state(i -> i
                        .namedEntity(created, "created")
                        .namedEntity(verificationToken, "verificationToken"))
                .throwWhenInvalid();
        accounts.insert(created);
        tokens.insert(verificationToken);
        return new Registration(name, minted.rawValue());
    }

    @Override
    @Transactional
    public void verifyEmail(String rawToken) {
        MethodObserver methodObserver = observer.forMethod("verifyEmail");
        methodObserver.arguments(i -> i.notBlank(rawToken, "rawToken")).throwWhenInvalid();

        Instant now = clock.instant();
        EmailVerificationToken token = redeemableToken(methodObserver, rawToken, TokenPurpose.VERIFY_EMAIL, now);
        EmailVerificationToken consumedToken = token.withConsumedAt(now);
        methodObserver
                .state(i -> i
                        .namedEntity(consumedToken, "consumedToken")
                        .notNull(consumedToken, EmailVerificationToken::consumedAt, "consumedToken.consumedAt"))
                .throwWhenInvalid();
        tokens.update(consumedToken);

        Account account = activeAccount(methodObserver, token.account());
        Account verified = account.withEmailVerified(true);
        if (policy.grantsVisionOnVerification()) {
            verified = verified.withAccess(AccessLevel.VISION);
        }
        methodObserver.namedEntity(verified, "verified").throwWhenInvalid();
        accounts.update(verified);
    }

    @Override
    public void grantVision(AccountName account) {
        MethodObserver methodObserver = observer.forMethod("grantVision");
        methodObserver.arguments(i -> i.entityName(account, "account")).throwWhenInvalid();
        Account existing = knownAccount(methodObserver, account, () -> new AccountNotFoundException(account));
        Account granted = existing.withAccess(AccessLevel.VISION);
        methodObserver.namedEntity(granted, "granted").throwWhenInvalid();
        accounts.update(granted);
    }

    @Override
    public void revokeVision(AccountName account) {
        MethodObserver methodObserver = observer.forMethod("revokeVision");
        methodObserver.arguments(i -> i.entityName(account, "account")).throwWhenInvalid();
        Account existing = knownAccount(methodObserver, account, () -> new AccountNotFoundException(account));
        Account revoked = existing.withAccess(AccessLevel.BROWSE_ONLY);
        methodObserver.namedEntity(revoked, "revoked").throwWhenInvalid();
        accounts.update(revoked);
    }

    @Override
    public void suspend(AccountName account) {
        MethodObserver methodObserver = observer.forMethod("suspend");
        methodObserver.arguments(i -> i.entityName(account, "account")).throwWhenInvalid();
        Account existing = knownAccount(methodObserver, account, () -> new AccountNotFoundException(account));
        Account suspended = existing.withStatus(AccountStatus.SUSPENDED);
        methodObserver.namedEntity(suspended, "suspended").throwWhenInvalid();
        accounts.update(suspended);
    }

    @Override
    public void reinstate(AccountName account) {
        MethodObserver methodObserver = observer.forMethod("reinstate");
        methodObserver.arguments(i -> i.entityName(account, "account")).throwWhenInvalid();
        Account existing = knownAccount(methodObserver, account, () -> new AccountNotFoundException(account));
        Account reinstated = existing.withStatus(AccountStatus.ACTIVE);
        methodObserver.namedEntity(reinstated, "reinstated").throwWhenInvalid();
        accounts.update(reinstated);
    }

    @Override
    public Optional<String> beginPasswordReset(String email) {
        MethodObserver methodObserver = observer.forMethod("beginPasswordReset");
        methodObserver.arguments(i -> i.email(email, "email")).throwWhenInvalid();
        Optional<Account> account = accounts.getByEmail(email);
        // The caller answers identically in every case (no enumeration through the response);
        // the metrics are the only place an unknown email or a broken account is distinguishable.
        // An unknown email is what the caller sent, so INFO (B1); a stored account that fails its
        // own invariants is the maintainer's, so WARN, and it gets no reset mail.
        InvariantObservation registered = methodObserver
                .state(i -> i.isPresent(account, "emailRegistered"))
                .observe(Level.INFO);
        if (!registered.violations().isEmpty()) {
            return Optional.empty();
        }
        InvariantObservation valid = methodObserver
                .state(i -> i.namedEntity(account.get(), "account"))
                .observe(Level.WARN);
        if (!valid.violations().isEmpty()) {
            return Optional.empty();
        }
        SecureTokens.MintedToken minted = secureTokens.mint();
        methodObserver.state(i -> i.valueObject(minted, "minted")).throwWhenInvalid();
        EmailVerificationToken resetToken = new EmailVerificationToken(
                EmailVerificationTokenId.create(),
                account.get().name(),
                minted.hash(),
                TokenPurpose.RESET_PASSWORD,
                clock.instant().plus(RESET_TTL),
                null);
        methodObserver.namedEntity(resetToken, "resetToken").throwWhenInvalid();
        tokens.insert(resetToken);
        return Optional.of(minted.rawValue());
    }

    @Override
    @Transactional
    public String resetPassword(String rawToken, String newPasswordHash) {
        MethodObserver methodObserver = observer.forMethod("resetPassword");
        methodObserver.arguments(i -> i
                .notBlank(rawToken, "rawToken")
                .notBlank(newPasswordHash, "newPasswordHash"))
                .throwWhenInvalid();

        Instant now = clock.instant();
        EmailVerificationToken token = redeemableToken(methodObserver, rawToken, TokenPurpose.RESET_PASSWORD, now);
        EmailVerificationToken consumedToken = token.withConsumedAt(now);
        methodObserver
                .state(i -> i
                        .namedEntity(consumedToken, "consumedToken")
                        .notNull(consumedToken, EmailVerificationToken::consumedAt, "consumedToken.consumedAt"))
                .throwWhenInvalid();
        tokens.update(consumedToken);

        Account account = activeAccount(methodObserver, token.account());
        Account passwordReset = account.withPasswordHash(newPasswordHash);
        methodObserver.namedEntity(passwordReset, "passwordReset").throwWhenInvalid();
        accounts.update(passwordReset);
        return passwordReset.email();
    }

    /**
     * One batch of the lapsed-registration purge (launch item 1.5, security finding S1). The
     * repository selects only never-verified {@code BROWSE_ONLY} {@code ACTIVE} accounts with no
     * live verification token, and both deletes re-check {@code emailVerified}, so an account
     * verified after the select is left whole. Each deleted account is observed as
     * {@code purged} (so the count of that name is how many were purged), and
     * {@code stillUnverified} records whether every candidate was still unverified at the
     * delete — a {@code false} is a registration verified in the moment between the two.
     *
     * <p>Each lapsed account read is observed as {@code lapsed} at WARN. One that fails its
     * invariants is suspect and is purged all the same (Pat, 2026-11-28); only an account without
     * a usable name is left out, since the deletes address accounts by name — it is counted under
     * {@code lapsed} and {@code name}, and never throws.
     */
    @Override
    @Transactional
    public Set<AccountName> purgeLapsedRegistrations(Integer limit) {
        MethodObserver methodObserver = observer.forMethod("purgeLapsedRegistrations");
        methodObserver.arguments(i -> i.inRange(limit, 1, PageRequest.MAX_PAGE_SIZE, "limit")).throwWhenInvalid();

        PageRequest first = PageRequest.first(limit);
        methodObserver.state(s -> s
                .criteria(first, "first"))
                .throwWhenInvalid();
        Page<Account> lapsed = accounts.getLapsedRegistrations(clock.instant(), first);
        Set<AccountName> candidates = new HashSet<>();
        for (Account account : lapsed.content()) {
            methodObserver.namedEntity(account, "lapsed").observe(Level.WARN);
            AccountName name = account == null ? null : account.name();
            if (methodObserver.state(s -> s
                    .entityName(name, "name"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            candidates.add(name);
        }
        if (candidates.isEmpty()) {
            return Set.of();
        }
        tokens.deleteForUnverifiedAccounts(candidates);
        Set<AccountName> deleted = accounts.deleteUnverified(candidates);

        methodObserver.state(i -> i.isTrue(deleted.equals(candidates), "stillUnverified")).observe(Level.WARN);
        for (Account account : lapsed.content()) {
            if (account != null && account.name() != null && deleted.contains(account.name())) {
                methodObserver.namedEntity(account, "purged").observe(Level.INFO);
            }
        }
        return deleted;
    }

    /**
     * Resolves a raw token to one that may be redeemed for {@code purpose} now, observing the
     * five ways it can fail under five names, in two steps — first {@code tokenKnown} and
     * {@code token} (a stored token that fails its own invariants), then {@code hasPurpose},
     * {@code isConsumed} and {@code isExpired} on a token known to be whole —
     * while throwing the one unchanged {@link InvalidTokenException} message, so the caller learns
     * nothing the metrics do.
     */
    private EmailVerificationToken redeemableToken(MethodObserver methodObserver, String rawToken,
                                                   TokenPurpose purpose, Instant now) {
        methodObserver.arguments(c -> c
                .notBlank(rawToken, "rawToken")
                .notNull(purpose, "purpose")
                .notNull(now, "now"))
                .throwWhenInvalid();
        Optional<EmailVerificationToken> found = tokens.getByTokenHash(secureTokens.hash(rawToken));
        EmailVerificationToken token = found.orElse(null);
        // A stored token that fails its own invariants answers exactly like an unknown one, and
        // is refused before its rules run on it (M3).
        methodObserver.state(i -> i
                .isTrue(found.isPresent(), "tokenKnown")
                .namedEntityOrNull(token, "token"))
                .throwWhenInvalid(() -> new InvalidTokenException("invalid token"));
        methodObserver.state(i -> i
                .isTrue(token.hasPurpose(purpose), "hasPurpose")
                .isFalse(token.isConsumed(), "isConsumed")
                .isFalse(token.isExpired(now), "isExpired"))
                .throwWhenInvalid(() -> new InvalidTokenException("invalid token"));
        return token;
    }

    /**
     * The token's owner, which must exist and be {@code ACTIVE} to redeem it — a suspended
     * account may not verify its way into VISION or reset its way back in. Observed as
     * {@code accountKnown}, {@code account} and {@code accountActive}; a missing, broken or
     * inactive account is the same unchanged {@link InvalidTokenException} to the caller.
     */
    private Account activeAccount(MethodObserver methodObserver, AccountName name) {
        Account account = knownAccount(methodObserver, name, () -> new InvalidTokenException("invalid token"));
        methodObserver.state(i -> i
                .isTrue(account.isActive(), "accountActive"))
                .throwWhenInvalid(() -> new InvalidTokenException("invalid token"));
        return account;
    }

    /**
     * Looks an account up by name and refuses, at ERROR through the caller's {@code refusal}, one
     * that is missing ({@code accountKnown}) or fails its own invariants ({@code account}, J4: the
     * consumer observes what the repository hands on). A stored account that is broken is never
     * changed or redeemed against: this fails closed (Pat, 2026-12-10).
     */
    private Account knownAccount(MethodObserver methodObserver, AccountName name, Supplier<? extends RuntimeException> refusal) {
        Optional<Account> found = accounts.getByName(name);
        Account account = found.orElse(null);
        methodObserver.state(i -> i
                .isTrue(found.isPresent(), "accountKnown")
                .namedEntityOrNull(account, "account"))
                .throwWhenInvalid(refusal);
        return account;
    }
}
