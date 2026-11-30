package com.naturalist.vision;

/**
 * Thrown by {@link VisionService#identify} when the image's bytes do not decode, before any model
 * call. It is the photo's fault, not a fault of ours: a caller may answer it as a bad photo, as it
 * answers {@code ImageRefusedException} from the image store. The adapter counts the failed decode
 * where it throws this, so a caller that answers it does not count it again.
 */
public final class UnreadableImageException extends IllegalArgumentException {

    public UnreadableImageException(String message, Throwable cause) {
        super(message, cause);
    }
}
