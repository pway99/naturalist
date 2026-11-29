package com.naturalist.console.auth;

import com.naturalist.account.Account;
import com.naturalist.account.AccountEntityCollections.AccountCollection;
import com.naturalist.account.AccountName;
import com.naturalist.account.AccountQuery;
import com.naturalist.console.admin.AdminProperties;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.naturalist.NaturalistQuery;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Login fails closed on a stored account that fails its own invariants. The seeded account is
 * linked to a real naturalist, so only the account's validity stands between it and a principal:
 * with a null status it would otherwise read as "not suspended" and be enabled.
 */
@SpringBootTest
class NaturalistUserDetailsServiceFailClosedTest {

    private static final String EMAIL = "gerald.durrell@naturalist.example";

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    @Autowired
    private AccountQuery accountQuery;
    @Autowired
    private NaturalistQuery naturalistQuery;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void tearDown() {
        Metrics.removeRegistry(meters);
    }

    @Test
    void loadUserByUsername_accountWithNullStatus_isRefusedAndCounted() {
        Account stored = accountQuery.getByEmail(EMAIL).orElseThrow();
        Account nullStatus = stored.withStatus(null);
        NaturalistUserDetailsService service = new NaturalistUserDetailsService(
                new AdminProperties("test-admin", "not-a-real-secret"),
                passwordEncoder,
                naturalistQuery,
                new ReadsAs(accountQuery, nullStatus));

        assertThatThrownBy(() -> service.loadUserByUsername(EMAIL))
                .isInstanceOf(UsernameNotFoundException.class);
        assertThat(violations("NaturalistUserDetailsService.loadUserByUsername.account.status")).isEqualTo(1);
    }

    private double violations(String name) {
        Counter counter = meters.find("naturalist.invariant.check").tag("outcome", "violated")
                .tag("name", name).counter();
        return counter == null ? 0 : counter.count();
    }

    /** The real account query, except that the login email reads as the given account. */
    private record ReadsAs(AccountQuery delegate, Account account) implements AccountQuery {

        @Override
        public Optional<Account> getByEmail(String email) {
            return Optional.of(account);
        }

        @Override
        public Optional<Account> getByName(AccountName name) {
            return delegate.getByName(name);
        }

        @Override
        public AccountCollection findByNameSet(Set<AccountName> nameSet) {
            return delegate.findByNameSet(nameSet);
        }

        @Override
        public Page<Account> findPage(PageRequest pageRequest) {
            return delegate.findPage(pageRequest);
        }
    }
}
