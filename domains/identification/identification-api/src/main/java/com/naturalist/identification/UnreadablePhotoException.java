package com.naturalist.identification;

/**
 * Thrown by {@link IdentificationCommand#identify} when the photo was stored but the model's reader cannot read its
 * bytes, before any model call. Nothing is kept and nothing is charged. It is the photo's fault, not a fault of ours:
 * a caller may answer it as a bad photo, as it answers {@code ImageRefusedException} from the image store. The refusal
 * is counted before it is thrown, so a caller that answers it does not count it again.
 */
public final class UnreadablePhotoException extends IllegalArgumentException {

    public UnreadablePhotoException(String message, Throwable cause) {
        super(message, cause);
    }
}
