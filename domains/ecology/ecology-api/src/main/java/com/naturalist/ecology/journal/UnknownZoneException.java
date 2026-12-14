package com.naturalist.ecology.journal;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by a journal command when the zone is not one the garden has ({@code zoneExists}), or the sub-zone does not
 * belong to the zone ({@code subZoneInZone}), with nothing written. The refusal is counted where it is thrown,
 * so a caller that answers it does not count it again.
 */
public final class UnknownZoneException extends InvariantViolationException {
    public UnknownZoneException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }
}
