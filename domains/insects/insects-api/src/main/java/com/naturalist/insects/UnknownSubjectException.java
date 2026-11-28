package com.naturalist.insects;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by an insects command when the taxon it was asked to attach a sighting or photo to is not in
 * the catalog ({@code subjectExists}), with nothing written. It is the one {@code InvariantViolationException}
 * a caller may answer as "no such insect" (a 404): any other one is a fault. The refusal is counted where it is
 * thrown, so a caller that answers it does not count it again.
 */
public final class UnknownSubjectException extends InvariantViolationException {
    public UnknownSubjectException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }
}
