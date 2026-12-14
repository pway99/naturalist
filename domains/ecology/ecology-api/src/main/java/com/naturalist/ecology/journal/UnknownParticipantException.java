package com.naturalist.ecology.journal;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by a journal command when a participant is not in the catalogue ({@code participantsCatalogued}), with
 * nothing written. A caller may answer it as "pick a catalogue entry"; the refusal is counted where it is
 * thrown, so a caller that answers it does not count it again.
 */
public final class UnknownParticipantException extends InvariantViolationException {
    public UnknownParticipantException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }
}
