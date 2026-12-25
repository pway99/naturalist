package com.naturalist.library;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown when the host to list is already a reference site, with nothing written. The refusal is counted where it is
 * thrown; a caller that answers it counts it under its own name.
 */
public final class ReferenceSiteListedException extends InvariantViolationException {
    public ReferenceSiteListedException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }
}
