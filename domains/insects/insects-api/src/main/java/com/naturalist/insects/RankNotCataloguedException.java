package com.naturalist.insects;

/**
 * Thrown by {@link InsectCommand.DescriptionCommand#redescribe} when the catalogue does not hold the rank. Nothing is
 * written. The refusal is counted where it is thrown, so a caller that answers it does not count it again.
 */
public final class RankNotCataloguedException extends RuntimeException {
    public RankNotCataloguedException() {
        super("Rank not catalogued");
    }
}
