package com.naturalist.account;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.util.function.Consumer;

@DboSchema(table = "account", primaryKey = "id", unique = {"name", "email"}, entity = Account.class)
final class AccountDbo implements Dbo {
    Long id;              // null before insert; DB identity fills it
    String name;
    String email;
    String passwordHash;
    boolean emailVerified;
    String access;
    String status;

    private static final Observer observer = Observer.forClass(AccountDbo.class);

    static AccountDbo from(Account a) {
        observer.arguments("from", i -> i
                .namedEntity(a, "account"))
                .throwWhenInvalid();
        AccountDbo d = new AccountDbo();
        d.name = NamedValues.value(a.name());
        d.email = a.email();
        d.passwordHash = a.passwordHash();
        d.emailVerified = a.emailVerified();
        d.access = a.access().name();
        d.status = a.status().name();
        return d;
    }

    Account toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new Account(
                AccountName.of(name),
                email,
                passwordHash,
                emailVerified,
                Enums.named(AccessLevel.class, access),
                Enums.named(AccountStatus.class, status));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .notBlank(email, "email")
                .maxLength(email, 255, "email")
                .notBlank(passwordHash, "passwordHash")
                .maxLength(passwordHash, Account.MAX_PASSWORD_HASH_LENGTH, "passwordHash")
                .notBlank(access, "access")
                .enumValue(access, AccessLevel.class, "access")
                .notBlank(status, "status")
                .enumValue(status, AccountStatus.class, "status");
    }
}
