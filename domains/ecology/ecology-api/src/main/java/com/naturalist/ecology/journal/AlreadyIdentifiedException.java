package com.naturalist.ecology.journal;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by {@link JournalCommand.SightingCommand#correctIdentified} when the sighting already carries an
 * identification ({@code notYetIdentified}), before any identification is spent and with nothing written. A caller
 * may answer it as "search for the others"; the refusal is counted where it is thrown, so a caller that answers it
 * does not count it again.
 */
public final class AlreadyIdentifiedException extends InvariantViolationException {
    public AlreadyIdentifiedException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }
}
