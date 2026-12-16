package com.naturalist.ecology.journal;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by a journal command when a retag or a correction would take away the organism a photo is submitted or shared
 * for ({@code shareSubjectKept}), with nothing written. A caller may answer it as "this photo is shared for that
 * organism" and point to {@link JournalCommand.SightingCommand#correctIdentification}, which moves the organism and its
 * photos to another organism instead of removing it; the refusal is counted where it is thrown, so a caller that answers it does not count it again.
 */
public final class ShareSubjectRemovedException extends InvariantViolationException {
    public ShareSubjectRemovedException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }
}
