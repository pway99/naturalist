package com.naturalist.insects;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by {@link InsectCommand.SightingCommand#updateNotes} when the notes were not saved: the observation
 * is missing, or the viewer did not record it. Both cases give this one answer, and its message does not
 * say which, so a caller learns nothing about which ids exist or who owns them. Each case is counted under
 * its own name where it is thrown, so a caller that answers it does not count it again.
 */
public final class NotesNotSavedException extends InvariantViolationException {
    public NotesNotSavedException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }

    @Override
    public String getMessage() {
        return "Notes not saved";
    }
}
