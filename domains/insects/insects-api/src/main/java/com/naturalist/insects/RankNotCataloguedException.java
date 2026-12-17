package com.naturalist.insects;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;

import java.util.Collection;

/**
 * Thrown by {@link InsectCommand.DescriptionCommand#redescribe} when the catalogue does not hold the rank. Nothing is
 * written. The refusal is counted where it is thrown, so a caller that answers it does not count it again.
 */
public final class RankNotCataloguedException extends InvariantViolationException {
    public RankNotCataloguedException(String scope, Collection<? extends Constraint<?>> violations) {
        super(scope, violations);
    }

    @Override
    public String getMessage() {
        return "Rank not catalogued";
    }
}
