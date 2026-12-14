package com.naturalist.ecology.journal;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by a journal command when the entry it was asked to act on is missing, or belongs to another naturalist.
 * Both cases give this one answer, and its message does not say which, so a caller learns nothing about which
 * ids exist or who owns them. Each case is counted under its own name where it is thrown, so a caller that
 * answers it ("no such entry", a 404) does not count it again.
 */
public final class EntryNotFoundException extends InvariantViolationException {
    public EntryNotFoundException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }

    @Override
    public String getMessage() {
        return "Entry not found";
    }
}
