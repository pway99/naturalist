package com.naturalist.insects;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by {@link InsectCommand.DescriptionCommand#redescribe} when the rank's description is not the placeholder:
 * real text is never written over. Nothing is written. The refusal is counted where it is thrown, so a caller that
 * answers it does not count it again.
 */
public final class DescriptionNotAPlaceholderException extends InvariantViolationException {
    public DescriptionNotAPlaceholderException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }

    @Override
    public String getMessage() {
        return "Description not a placeholder";
    }
}
