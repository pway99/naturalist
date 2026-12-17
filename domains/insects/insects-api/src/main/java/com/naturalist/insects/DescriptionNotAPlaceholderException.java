package com.naturalist.insects;

/**
 * Thrown by {@link InsectCommand.DescriptionCommand#redescribe} when the rank's description is not the placeholder:
 * real text is never written over. Nothing is written. The refusal is counted where it is thrown, so a caller that
 * answers it does not count it again.
 */
public final class DescriptionNotAPlaceholderException extends RuntimeException {
    public DescriptionNotAPlaceholderException() {
        super("Description not a placeholder");
    }
}
