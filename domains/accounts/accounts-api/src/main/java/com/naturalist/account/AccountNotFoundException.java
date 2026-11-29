package com.naturalist.account;

import com.naturalist.ddd.NamedValues;

/**
 * Thrown when a command targets an {@link AccountName} that no account carries — e.g. an admin
 * grant/revoke against a stale handle.
 */
public class AccountNotFoundException extends RuntimeException {

    public AccountNotFoundException(AccountName account) {
        super("account not found: " + NamedValues.value(account));
    }
}
