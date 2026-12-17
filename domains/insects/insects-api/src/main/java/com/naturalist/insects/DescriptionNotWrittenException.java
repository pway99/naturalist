package com.naturalist.insects;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by {@link InsectCommand.DescriptionCommand#redescribe} when no real description could be written:
 * EOL does not know the rank, or the writer fell back to the placeholder. The rank keeps what it had and
 * nothing is cited. The refusal is counted where it is thrown, so a caller that answers it does not count it again.
 */
public final class DescriptionNotWrittenException extends InvariantViolationException {
    public DescriptionNotWrittenException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }

    @Override
    public String getMessage() {
        return "Description not written";
    }
}
