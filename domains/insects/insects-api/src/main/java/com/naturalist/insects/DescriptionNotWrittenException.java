package com.naturalist.insects;

/**
 * Thrown by {@link InsectCommand.DescriptionCommand#redescribe} when no real description could be written: the
 * authority knows nothing of the rank, or the writer fell back to the placeholder. The rank keeps what it had and
 * nothing is cited. The refusal is counted where it is thrown, so a caller that answers it does not count it again.
 */
public final class DescriptionNotWrittenException extends RuntimeException {
    public DescriptionNotWrittenException() {
        super("Description not written");
    }
}
