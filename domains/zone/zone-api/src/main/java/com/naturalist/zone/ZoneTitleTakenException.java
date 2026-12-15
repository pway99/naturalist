package com.naturalist.zone;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by a zone command when the owner already has a zone with that title, with nothing written. The refusal is
 * counted where it is thrown, so a caller that answers it does not count it again.
 */
public final class ZoneTitleTakenException extends InvariantViolationException {
    public ZoneTitleTakenException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }
}
