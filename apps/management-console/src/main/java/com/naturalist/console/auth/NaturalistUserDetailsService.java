package com.naturalist.console.auth;

import com.naturalist.account.Account;
import com.naturalist.account.AccessLevel;
import com.naturalist.account.AccountQuery;
import com.naturalist.account.AccountStatus;
import com.naturalist.console.admin.AdminProperties;
import com.naturalist.ddd.EmailAddress;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.Naturalist;
import com.naturalist.naturalist.NaturalistQuery;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.Optional;

/**
 * Authenticates the config admin first (unchanged {@link AdminProperties} path,
 * {@code ROLE_ADMIN}); otherwise resolves an {@link Account} by login email and
 * builds a {@link NaturalistPrincipal} ({@code ROLE_NATURALIST}). This class
 * and {@link CurrentNaturalist}/{@link CurrentNaturalistView} are the only places that
 * turn a username into a naturalist identity (design: seam discipline).
 *
 * <p><strong>Observability.</strong> Login is the attack surface, so the {@link Observer} runs
 * in {@link Observer.MonitoringMode#ALWAYS} and every resolution decision is a named
 * constraint, each case counted under one name. What the caller sent is signal, observed at
 * {@link Level#INFO} (B1): {@code username} (a non-email login, refused as not found),
 * {@code accountKnown} (a typo or email guessing) and {@code isConfigAdmin}. One attempt asks
 * nothing of anyone; an attack shows as their rate, which an alert reads whatever the level.
 * Once the account is known, {@link Level#WARN}: {@code account} and {@code naturalist} (a stored
 * row that fails its own invariants), {@code naturalistLinked} (an orphaned account — a
 * data-integrity hole) and {@code accountActive} (a suspended account trying to get back in,
 * worth a look by whoever suspended it). A login without {@code accountKnown}, a valid
 * {@code account} or {@code naturalistLinked} is refused as not found: login fails closed on a
 * stored account that fails its own invariants.
 * Spring's {@code DaoAuthenticationProvider} hides "user not found"
 * from the caller as bad credentials; these metrics are where the distinction survives, so an
 * operator can tell email enumeration from password guessing. The downstream outcome of the
 * attempt itself (bad password, locked) is observed by {@link AuthenticationEventObserver}.
 *
 * <p>The admin password hash is computed once at construction — encoding it per attempt
 * handed one BCrypt round of CPU to anyone flooding {@code /login}.
 */
@Service
class NaturalistUserDetailsService implements UserDetailsService {

    private static final Observer observer =
            Observer.forClass(NaturalistUserDetailsService.class, Observer.MonitoringMode.ALWAYS);

    private final AdminProperties admin;
    private final String adminPasswordHash;
    private final NaturalistQuery naturalistQuery;
    private final AccountQuery accountQuery;

    NaturalistUserDetailsService(AdminProperties admin,
                                 PasswordEncoder passwordEncoder,
                                 NaturalistQuery naturalistQuery,
                                 AccountQuery accountQuery) {
        this.admin = Objects.requireNonNull(admin, "admin must not be null");
        this.adminPasswordHash = Objects.requireNonNull(passwordEncoder, "passwordEncoder must not be null")
                .encode(admin.password());
        this.naturalistQuery = Objects.requireNonNull(naturalistQuery, "naturalistQuery must not be null");
        this.accountQuery = Objects.requireNonNull(accountQuery, "accountQuery must not be null");
    }

    //TODO: We need to revisit userName since an email is rqueired, I bleieve there is a work item for this in the todo docs
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        MethodObserver methodObserver = observer.forMethod("loadUserByUsername");
        methodObserver.arguments(c -> c
                .notNull(username, "username"))
                .throwWhenInvalid();
        boolean isConfigAdmin = admin.username().equals(username);
        if (isConfigAdmin) {
            methodObserver
                    .state(i -> i.isTrue(isConfigAdmin, "isConfigAdmin"))
                    .observe(Level.INFO);
            return User.withUsername(admin.username())
                    .password(adminPasswordHash)
                    .roles("ADMIN")
                    .build();
        }

        // Canonical form — registration stored the address through the same EmailAddress.of.
        EmailAddress email = EmailAddress.of(username);
        // A malformed login is "not found", not a 500: Spring Security takes the answer as an exception.
        methodObserver
                .state(i -> i.emailAddress(email, "username"))
                .throwWhenInvalid(Level.INFO, () -> new UsernameNotFoundException(username));
        Optional<Account> found = accountQuery.getByEmail(NamedValues.value(email));

        // What the caller sent is signal, counted at INFO (B1); an attack shows as its rate.
        methodObserver
                .state(i -> i.isPresent(found, "accountKnown"))
                .throwWhenInvalid(Level.INFO, () -> new UsernameNotFoundException(username));
        // Login fails closed: only an account that holds its own invariants resolves. A stored row
        // that fails them is the maintainer's, counted at WARN, and refused as not found — a null
        // status must never read as "not suspended".
        methodObserver
                .state(i -> i.namedEntity(found.get(), "account"))
                .throwWhenInvalid(Level.WARN, () -> new UsernameNotFoundException(username));
        // A suspended account trying to get back in is worth a look: counted at WARN, and left to
        // Spring's lock check. A broken link or row is the maintainer's, also WARN.
        methodObserver
                .state(i -> i.isTrue(found.get().isActive(), "accountActive"))
                .observe(Level.WARN);
        Optional<Naturalist> naturalist = naturalistQuery.byAccount(found.get().name());
        methodObserver
                .state(i -> i.isPresent(naturalist, "naturalistLinked"))
                .throwWhenInvalid(Level.WARN, () -> new UsernameNotFoundException(username));
        methodObserver
                .state(i -> i.namedEntity(naturalist.get(), "naturalist"))
                .throwWhenInvalid(Level.WARN, () -> new UsernameNotFoundException(username));
        Account resolved = found.get();
        return new NaturalistPrincipal(
                naturalist.get().name(),
                naturalist.get().givenName(),
                resolved.email(),
                resolved.passwordHash(),
                resolved.access() == AccessLevel.VISION,
                resolved.emailVerified(),
                resolved.status() != AccountStatus.SUSPENDED);
    }
}
