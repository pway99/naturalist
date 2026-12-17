package com.naturalist.ecology.journal;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by an identification submit ({@link JournalCommand.SightingCommand#recordIdentified},
 * {@link JournalCommand.SightingCommand#correctIdentified}, {@link JournalCommand.PendingIdentificationCommand#retry})
 * when the naturalist already has {@link JournalCommand.PendingIdentificationCommand#MAX_WAITING} requests waiting
 * ({@code fewerThanMaxWaiting}), before the photo is stored or anything is written. The refusal is counted where it is
 * thrown, so a caller that answers it does not count it again.
 */
public final class TooManyPendingIdentificationsException extends InvariantViolationException {
    public TooManyPendingIdentificationsException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }
}
