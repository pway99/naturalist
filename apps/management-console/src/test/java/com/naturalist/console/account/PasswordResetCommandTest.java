package com.naturalist.console.account;

import com.naturalist.account.Account;
import com.naturalist.account.AccountCommand;
import com.naturalist.account.AccountName;
import com.naturalist.account.AccountQuery;
import com.naturalist.account.InvalidTokenException;
import com.naturalist.ddd.EmailAddress;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;
import com.naturalist.resilience.RateLimitExceededException;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Password reset composed at the app root, over the in-memory doubles. Each test takes its own
 * client key and its own email, so no test spends another's rate-limit budget.
 */
@SpringBootTest
class PasswordResetCommandTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final AtomicInteger COUNTER = new AtomicInteger();

    @Autowired
    PasswordResetCommand command;
    @Autowired
    AccountCommand accountCommand;
    @Autowired
    AccountQuery accountQuery;
    @Autowired
    PasswordEncoder encoder;
    @Autowired
    Resilience resilience;

    private static String freshClient() {
        return "203.0.113." + COUNTER.incrementAndGet();
    }

    private static String freshEmail() {
        return "reset-" + COUNTER.incrementAndGet() + "@example.org";
    }

    private String registered(String email) {
        accountCommand.register(email, encoder.encode("old password 1"));
        return email;
    }

    private String tokenFor(String email) {
        return command.request(freshClient(), EmailAddress.of(email)).orElseThrow();
    }

    @Test
    void request_knownEmail_returnsToken() {
        String email = registered(freshEmail());

        assertThat(command.request(freshClient(), EmailAddress.of(email))).isPresent();
    }

    @Test
    void request_unknownEmail_returnsEmpty() {
        assertThat(command.request(freshClient(), EmailAddress.of(freshEmail()))).isEmpty();
    }

    @Test
    void request_accountPurgedBeforeTheTokenIsSaved_returnsEmpty() {
        // The lapsed-registration purge deleting the account between the lookup and the token's
        // insert: the insert finds no account and throws.
        AccountCommand vanishing = (AccountCommand) Proxy.newProxyInstance(
                AccountCommand.class.getClassLoader(), new Class<?>[]{AccountCommand.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("beginPasswordReset")) {
                        throw new EntityNotFoundException(AccountName.create());
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        PasswordResetCommand racing = new PasswordResetCommand(vanishing, encoder, resilience);

        assertThat(racing.request(freshClient(), EmailAddress.of(freshEmail()))).isEmpty();
    }

    @Test
    void request_overClientLimit_isRefused() {
        String client = freshClient();
        EmailAddress email = EmailAddress.of(freshEmail());
        for (int i = 0; i < 3; i++) {
            command.request(client, email);
        }

        assertThatThrownBy(() -> command.request(client, email))
                .isInstanceOfSatisfying(RateLimitExceededException.class, e ->
                        assertThat(e.strategyName()).isEqualTo(PasswordResetCommand.CLIENT_RATE_STRATEGY));

        assertThat(counts.violations("PasswordResetCommand.acquirePermit.permitGranted")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("warn"));
    }

    @Test
    void reset_returnsEmail_andSetsPassword() {
        String email = registered(freshEmail());
        String token = tokenFor(email);

        assertThat(command.reset(freshClient(), token, "new password 1", "new password 1")).isEqualTo(email);

        Optional<Account> account = accountQuery.getByEmail(email);
        assertThat(account).isPresent();
        assertThat(encoder.matches("new password 1", account.get().passwordHash())).isTrue();
    }

    @Test
    void reset_refusedPassword_leavesTokenUsable() {
        String email = registered(freshEmail());
        String token = tokenFor(email);

        assertRefused(token, "short", "short", "password.length");
        assertRefused(token, "x".repeat(73), "x".repeat(73), "password.bytes");
        assertRefused(token, "new password 1", "other password 1", "password.confirmation");

        assertThat(command.reset(freshClient(), token, "new password 1", "new password 1")).isEqualTo(email);
    }

    private void assertRefused(String token, String password, String confirmation, String violation) {
        assertThatThrownBy(() -> command.reset(freshClient(), token, password, confirmation))
                .isInstanceOfSatisfying(InvariantViolationException.class, e -> {
                    List<String> names = e.violations().stream().map(Constraint::name).toList();
                    assertThat(names).anyMatch(n -> n.endsWith(violation));
                });
    }

    @Test
    void reset_usedToken_isInvalid() {
        String token = tokenFor(registered(freshEmail()));
        command.reset(freshClient(), token, "new password 1", "new password 1");

        assertThatThrownBy(() -> command.reset(freshClient(), token, "newer password 1", "newer password 1"))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void reset_overClientLimit_isRefused() {
        String client = freshClient();
        for (int i = 0; i < 10; i++) {
            assertThatThrownBy(() -> command.reset(client, "junk-token", "new password 1", "new password 1"))
                    .isInstanceOf(InvalidTokenException.class);
        }

        assertThatThrownBy(() -> command.reset(client, "junk-token", "new password 1", "new password 1"))
                .isInstanceOfSatisfying(RateLimitExceededException.class, e ->
                        assertThat(e.strategyName()).isEqualTo(PasswordResetCommand.REDEEM_CLIENT_RATE_STRATEGY));
    }
}
