package com.naturalist.zone;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by a zone command when the zone does not exist or belongs to another naturalist. Both cases give this one
 * answer, and its message does not say which, so a caller learns nothing about which zones exist or who owns them.
 * Each case is counted under its own name where it is thrown, so a caller that answers it does not count it again.
 */
public final class NotZoneOwnerException extends InvariantViolationException {
    public NotZoneOwnerException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }

    @Override
    public String getMessage() {
        return "Not the owner of that zone";
    }
}
