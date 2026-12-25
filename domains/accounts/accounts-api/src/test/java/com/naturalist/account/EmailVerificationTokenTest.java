package com.naturalist.account;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class EmailVerificationTokenTest {

    private static final Observer observer = Observer.forClass(EmailVerificationTokenTest.class);

    private static EmailVerificationToken sample() {
        return new EmailVerificationToken(
                EmailVerificationTokenId.create(),
                AccountName.of("acct-018f3a2e9b71"),
                "sha256:abcdef0123456789abcdef0123456789",
                TokenPurpose.VERIFY_EMAIL,
                Instant.parse("2026-09-01T00:00:00Z"),
                null);
    }

    @Test
    void exposesComponentsByValue() {
        EmailVerificationToken token = sample();
        assertThat(token.account()).isEqualTo(AccountName.of("acct-018f3a2e9b71"));
        assertThat(token.purpose()).isEqualTo(TokenPurpose.VERIFY_EMAIL);
        assertThat(token.expiresAt()).isEqualTo(Instant.parse("2026-09-01T00:00:00Z"));
        assertThat(token.consumedAt()).isNull();
    }

    @Test
    void withConsumedAt_marksRedeemedAndLeavesIdentityUnchanged() {
        EmailVerificationToken token = sample();
        Instant consumedAt = Instant.parse("2026-08-31T12:00:00Z");

        EmailVerificationToken redeemed = token.withConsumedAt(consumedAt);

        assertThat(redeemed.consumedAt()).isEqualTo(consumedAt);
        assertThat(redeemed.id()).isEqualTo(token.id());
        assertThat(token.consumedAt()).isNull();
    }

    @Test
    void redeemedAsItExpires_isValid() {
        MethodObserver methodObserver = observer.forMethod("redeemedAsItExpires_isValid");

        InvariantObservation result = methodObserver.observable(sample().withConsumedAt(sample().expiresAt()), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint())).isEmpty();
    }

    @Test
    void redeemedAfterItExpired_isRefused() {
        MethodObserver methodObserver = observer.forMethod("redeemedAfterItExpired_isRefused");

        InvariantObservation result = methodObserver.observable(sample().withConsumedAt(sample().expiresAt().plusSeconds(1)), "subject");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".subject.consumedNotAfterExpiry");
    }
}
