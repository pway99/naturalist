package com.naturalist.zone;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by a zone command when the owner already has a zone with that name, with nothing written. The refusal is
 * counted where it is thrown, so a caller that answers it does not count it again.
 */
public final class ZoneNameTakenException extends InvariantViolationException {
    public ZoneNameTakenException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }
}
