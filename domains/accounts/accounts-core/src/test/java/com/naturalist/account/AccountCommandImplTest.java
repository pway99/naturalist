package com.naturalist.account;

import java.util.List;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Page;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link AccountCommandImpl}, built by the test graph over the in-memory mocks
 * with production's {@link SecureTokens} and the policy {@link AccountsTestContextInternal} provides:
 * self-serve unless a test chooses another before the command is built, which is why the command comes
 * from {@code nte.get} and not a {@code @Wired} field. Time is a {@code @Fake Clock} the test moves
 * forward, so expiry is exercised without the wall clock. The seeded catalog ({@code accounts.json},
 * {@code email-verification-tokens.json}) supplies the duplicate-email case.
 */
class AccountCommandImplTest {

    private static final Instant MINT_TIME = Instant.parse("2026-09-01T10:00:00Z");

    /**
     * Checks in {@code nte.counts()} are named under {@code AccountCommandImpl}, the production class: the graph's
     * traced subclass is synthetic, and {@code Observer} names a synthetic class for the class it extends.
     */
    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake(Clock.class)
    MovingClock clock = new MovingClock(MINT_TIME);

    @Wired
    AccountRepository.AccountEntityRepository accounts;

    @Wired
    AccountRepository.VerificationTokenRepository tokens;

    @Wired
    SecureTokens secureTokens;

    /** The graph's command, built on first use under the policy chosen so far (self-serve by default). */
    private AccountCommand command() {
        return nte.get(AccountCommand.class);
    }

    /** The graph's command under {@code policy}; call before anything else has built the command. */
    private AccountCommand command(AccountPolicy policy) {
        nte.context(AccountsTestContextInternal.class).policy(policy);
        return command();
    }

    /** A fixed clock the test moves forward, so one command sees a token minted and later expired. */
    static final class MovingClock extends Clock {
        private Instant now;

        MovingClock(Instant start) {
            this.now = start;
        }

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void register_createsUnverifiedBrowseOnlyActiveAccount() {
        command().register("newbie@example.org", "{bcrypt}$2a$10$hash");

        Account account = accounts.getByEmail("newbie@example.org").orElseThrow();
        assertThat(account.emailVerified()).isFalse();
        assertThat(account.access()).isEqualTo(AccessLevel.BROWSE_ONLY);
        assertThat(account.status()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void register_returnsRawTokenAndPersistsOnlyItsHash() {
        AccountCommand.Registration reg = command().register("newbie@example.org", "hash");

        assertThat(reg.rawToken()).isNotBlank();
        assertThat(tokens.getByTokenHash(secureTokens.hash(reg.rawToken()))).isPresent();
    }

    @Test
    void register_rejectsDuplicateEmail() {
        assertThatThrownBy(() -> command().register("gerald.durrell@naturalist.example", "hash"))
                .isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    void register_rejectsMalformedEmail() {
        assertThatThrownBy(() -> command().register("not-an-email", "hash"))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("email");
    }

    @Test
    void verifyEmail_selfServe_setsVerifiedAndGrantsVision() {
        AccountCommand cmd = command(AccountPolicy.selfServe());
        AccountCommand.Registration reg = cmd.register("verify-me@example.org", "hash");

        cmd.verifyEmail(reg.rawToken());

        Account account = accounts.getByEmail("verify-me@example.org").orElseThrow();
        assertThat(account.emailVerified()).isTrue();
        assertThat(account.access()).isEqualTo(AccessLevel.VISION);
    }

    @Test
    void verifyEmail_requestMode_verifiesButWithholdsVision() {
        AccountCommand cmd = command(AccountPolicy.request());
        AccountCommand.Registration reg = cmd.register("verify-me@example.org", "hash");

        cmd.verifyEmail(reg.rawToken());

        Account account = accounts.getByEmail("verify-me@example.org").orElseThrow();
        assertThat(account.emailVerified()).isTrue();
        assertThat(account.access()).isEqualTo(AccessLevel.BROWSE_ONLY);
    }

    @Test
    void verifyEmail_rejectsUnknownToken() {
        assertThatThrownBy(() -> command().verifyEmail("never-minted"))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void verifyEmail_rejectsAlreadyConsumedToken() {
        AccountCommand cmd = command();
        AccountCommand.Registration reg = cmd.register("once@example.org", "hash");
        cmd.verifyEmail(reg.rawToken());

        assertThatThrownBy(() -> cmd.verifyEmail(reg.rawToken()))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void verifyEmail_rejectsExpiredToken() {
        AccountCommand cmd = command();
        AccountCommand.Registration reg = cmd.register("late@example.org", "hash");

        // token TTL is 24h from MINT_TIME; verify 25h later
        clock.advance(Duration.ofHours(25));
        assertThatThrownBy(() -> cmd.verifyEmail(reg.rawToken()))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void verifyEmail_rejectsBlankToken() {
        assertThatThrownBy(() -> command().verifyEmail(""))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("rawToken");
    }

    @Test
    void grantVision_setsVisionAccess() {
        // acct-018f3a2ef533 is a seeded BROWSE_ONLY account
        command(AccountPolicy.request()).grantVision(AccountName.of("acct-018f3a2ef533"));

        assertThat(accounts.getByName(AccountName.of("acct-018f3a2ef533")).orElseThrow().access())
                .isEqualTo(AccessLevel.VISION);
    }

    @Test
    void grantVision_rejectsUnknownAccount() {
        assertThatThrownBy(() ->
                command(AccountPolicy.request()).grantVision(AccountName.of("acct-nobody")))
                .isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    void revokeVision_setsBrowseOnly() {
        // acct-018f3a2e9b71 is a seeded VISION account
        command(AccountPolicy.request()).revokeVision(AccountName.of("acct-018f3a2e9b71"));

        assertThat(accounts.getByName(AccountName.of("acct-018f3a2e9b71")).orElseThrow().access())
                .isEqualTo(AccessLevel.BROWSE_ONLY);
    }

    @Test
    void beginPasswordReset_existingEmail_returnsToken() {
        AccountCommand cmd = command();
        cmd.register("resetme@example.org", "old-hash");

        assertThat(cmd.beginPasswordReset("resetme@example.org")).isPresent();
    }

    @Test
    void beginPasswordReset_unknownEmail_returnsEmpty() {
        assertThat(command().beginPasswordReset("ghost@example.org")).isEmpty();
    }

    @Test
    void resetPassword_setsNewPasswordHash() {
        AccountCommand cmd = command();
        cmd.register("resetme@example.org", "old-hash");
        String rawToken = cmd.beginPasswordReset("resetme@example.org").orElseThrow();

        String returned = cmd.resetPassword(rawToken, "new-hash");

        assertThat(returned).isEqualTo("resetme@example.org");
        assertThat(accounts.getByEmail("resetme@example.org").orElseThrow().passwordHash())
                .isEqualTo("new-hash");
    }

    @Test
    void resetPassword_rejectsVerificationToken() {
        AccountCommand cmd = command();
        AccountCommand.Registration reg = cmd.register("mixed@example.org", "hash");

        // reg.rawToken() is a VERIFY_EMAIL token — the wrong purpose for a reset
        assertThatThrownBy(() -> cmd.resetPassword(reg.rawToken(), "new-hash"))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void resetPassword_rejectsUnknownToken() {
        assertThatThrownBy(() -> command().resetPassword("never-minted", "new-hash"))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void register_duplicateEmail_isObservedAsEmailUnregisteredViolation() {
        assertThatThrownBy(() -> command().register("gerald.durrell@naturalist.example", "hash"))
                .isInstanceOf(DuplicateEmailException.class);

        assertThat(nte.counts().violations("AccountCommandImpl.register.emailUnregistered")).hasSize(1);
        assertThat(nte.counts().held("AccountCommandImpl.register.emailUnregistered")).isEmpty();
    }

    @Test
    void register_newEmail_isObservedAsBaseline() {
        command().register("newbie@example.org", "hash");

        assertThat(nte.counts().held("AccountCommandImpl.register.emailUnregistered")).hasSize(1);
        assertThat(nte.counts().violations("AccountCommandImpl.register.emailUnregistered")).isEmpty();
        // The written account is observed on the success path (ADR-017 producer rule).
        assertThat(nte.counts().held("AccountCommandImpl.register.created.email")).hasSize(1);
    }

    @Test
    void verifyEmail_eachInvalidTokenCause_isObservedUnderItsOwnName() {
        AccountCommand cmd = command();

        // unknown: never minted
        assertThatThrownBy(() -> cmd.verifyEmail("never-minted")).isInstanceOf(InvalidTokenException.class);
        assertThat(nte.counts().violations("AccountCommandImpl.verifyEmail.tokenKnown")).hasSize(1);

        // consumed: redeemed twice
        AccountCommand.Registration once = cmd.register("once@example.org", "hash");
        cmd.verifyEmail(once.rawToken());
        assertThatThrownBy(() -> cmd.verifyEmail(once.rawToken())).isInstanceOf(InvalidTokenException.class);
        assertThat(nte.counts().violations("AccountCommandImpl.verifyEmail.isConsumed")).hasSize(1);

        // wrong purpose: a verification token offered as a reset
        AccountCommand.Registration mixed = cmd.register("mixed@example.org", "hash");
        assertThatThrownBy(() -> cmd.resetPassword(mixed.rawToken(), "new-hash")).isInstanceOf(InvalidTokenException.class);
        assertThat(nte.counts().violations("AccountCommandImpl.resetPassword.hasPurpose")).hasSize(1);

        // expired: 25h after a 24h TTL
        AccountCommand.Registration late = cmd.register("late@example.org", "hash");
        clock.advance(Duration.ofHours(25));
        assertThatThrownBy(() -> cmd.verifyEmail(late.rawToken())).isInstanceOf(InvalidTokenException.class);
        assertThat(nte.counts().violations("AccountCommandImpl.verifyEmail.isExpired")).hasSize(1);

        // the message never distinguishes them; only the metric names do
        assertThat(nte.counts().violations("AccountCommandImpl.verifyEmail.hasPurpose")).isEmpty();
        assertThat(nte.counts().violations("AccountCommandImpl.resetPassword.tokenKnown")).isEmpty();
    }

    @Test
    void beginPasswordReset_unknownEmail_isObservedThoughTheResponseIsIdentical() {
        assertThat(command().beginPasswordReset("ghost@example.org")).isEmpty();

        assertThat(nte.counts().violations("AccountCommandImpl.beginPasswordReset.emailRegistered")).hasSize(1);
    }

    @Test
    void verifyEmail_suspendedAccount_isRejectedAndObserved() {
        AccountCommand cmd = command();
        AccountCommand.Registration reg = cmd.register("banned@example.org", "hash");
        Account account = accounts.getByEmail("banned@example.org").orElseThrow();
        accounts.update(account.withStatus(AccountStatus.SUSPENDED));

        assertThatThrownBy(() -> cmd.verifyEmail(reg.rawToken())).isInstanceOf(InvalidTokenException.class);

        assertThat(nte.counts().violations("AccountCommandImpl.verifyEmail.accountActive")).hasSize(1);
        assertThat(accounts.getByEmail("banned@example.org").orElseThrow().access()).isEqualTo(AccessLevel.BROWSE_ONLY);
    }

    @Test
    void suspend_andReinstate_flipStatusAndAreObserved() {
        AccountCommand cmd = command();
        cmd.register("troublemaker@example.org", "hash");
        AccountName name = accounts.getByEmail("troublemaker@example.org").orElseThrow().name();

        cmd.suspend(name);
        assertThat(accounts.getByName(name).orElseThrow().status()).isEqualTo(AccountStatus.SUSPENDED);
        assertThat(nte.counts().held("AccountCommandImpl.suspend.accountKnown")).hasSize(1);
        assertThat(nte.counts().held("AccountCommandImpl.suspend.suspended.status")).hasSize(1);

        cmd.reinstate(name);
        assertThat(accounts.getByName(name).orElseThrow().status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(nte.counts().held("AccountCommandImpl.reinstate.accountKnown")).hasSize(1);
    }

    @Test
    void suspend_unknownAccount_isRejectedAndObserved() {
        assertThatThrownBy(() -> command().suspend(AccountName.create()))
                .isInstanceOf(AccountNotFoundException.class);

        assertThat(nte.counts().violations("AccountCommandImpl.suspend.accountKnown")).hasSize(1);
    }

    @Test
    void purgeLapsedRegistrations_deletesRegistrationOnceItsTokenExpiredAndFreesTheEmail() {
        AccountCommand cmd = command();
        AccountCommand.Registration squatted = cmd.register("victim@example.org", "hash");
        clock.advance(Duration.ofHours(25));

        Set<AccountName> purged = cmd.purgeLapsedRegistrations(100);

        assertThat(purged).containsExactly(squatted.account());
        assertThat(accounts.getByName(squatted.account())).isEmpty();
        assertThat(tokens.getByTokenHash(secureTokens.hash(squatted.rawToken()))).isEmpty();
        // The real owner can now register the address the squatter held.
        AccountCommand.Registration owner = cmd.register("victim@example.org", "hash");
        assertThat(owner.account()).isNotEqualTo(squatted.account());
    }

    @Test
    void purgeLapsedRegistrations_leavesRegistrationWhoseLinkIsStillLive() {
        AccountCommand cmd = command();
        AccountCommand.Registration fresh = cmd.register("fresh@example.org", "hash");
        clock.advance(Duration.ofHours(23));

        assertThat(cmd.purgeLapsedRegistrations(100)).isEmpty();
        assertThat(accounts.getByName(fresh.account())).isPresent();
    }

    @Test
    void purgeLapsedRegistrations_neverDeletesVerifiedAccount() {
        AccountCommand cmd = command();
        AccountCommand.Registration verified = cmd.register("verified@example.org", "hash");
        cmd.verifyEmail(verified.rawToken());
        clock.advance(Duration.ofDays(60));

        Set<AccountName> purged = cmd.purgeLapsedRegistrations(100);

        assertThat(purged).doesNotContain(verified.account());
        assertThat(accounts.getByName(verified.account())).isPresent();
        assertThat(tokens.getByTokenHash(secureTokens.hash(verified.rawToken()))).isPresent();
    }

    @Test
    void purgeLapsedRegistrations_deletesAtMostLimit() {
        AccountCommand cmd = command();
        cmd.register("first@example.org", "hash");
        cmd.register("second@example.org", "hash");
        clock.advance(Duration.ofHours(25));

        assertThat(cmd.purgeLapsedRegistrations(1)).hasSize(1);
    }

    @Test
    void purgeLapsedRegistrations_rejectsLimitOutOfRange() {
        assertThatThrownBy(() -> command().purgeLapsedRegistrations(0))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("limit");
    }

    @Test
    void purgeLapsedRegistrations_observesEachPurgedAccount() {
        AccountCommand cmd = command();
        cmd.register("observed@example.org", "hash");
        clock.advance(Duration.ofHours(25));

        cmd.purgeLapsedRegistrations(100);

        assertThat(nte.counts().held("AccountCommandImpl.purgeLapsedRegistrations.purged.name")).hasSize(1);
        assertThat(nte.counts().held("AccountCommandImpl.purgeLapsedRegistrations.stillUnverified")).hasSize(1);
        assertThat(nte.counts().violations("AccountCommandImpl.purgeLapsedRegistrations.stillUnverified")).isEmpty();
    }

    /** The deletes address accounts by name, so a name that breaks its rules is left out, and the others still go. */
    @Test
    void purgeLapsedRegistrations_anUnusableName_isCountedAndLeftOut() {
        AccountCommand.Registration lapsed = command().register("lapsed@example.org", "hash");
        clock.advance(Duration.ofHours(25));
        AccountRepositoryMock withUnusableName = new AccountRepositoryMock(nte) {
            @Override
            public Page<Account> getLapsedRegistrations(Instant now, PageRequest pageRequest) {
                Account unusable = new Account(AccountName.of("Not A Slug"), "other@example.org", "hash", false,
                        AccessLevel.BROWSE_ONLY, AccountStatus.ACTIVE);
                return new Page<>(List.of(unusable, accounts.getByName(lapsed.account()).orElseThrow()), 0, 100, 0, false);
            }
        };
        AccountCommand cmd = new AccountCommandImpl(withUnusableName, tokens, secureTokens, clock, AccountPolicy.selfServe());

        assertThat(cmd.purgeLapsedRegistrations(100)).containsExactly(lapsed.account());

        assertThat(nte.counts().violations("AccountCommandImpl.purgeLapsedRegistrations.name")).hasSize(1);
    }
}
