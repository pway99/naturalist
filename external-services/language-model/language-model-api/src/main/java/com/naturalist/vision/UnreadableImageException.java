package com.naturalist.vision;

/**
 * Thrown by {@link VisionService#identify} when the image's bytes cannot be read, before any model
 * call: no reader recognises them, their header declares more pixels than the adapter decodes, or
 * they do not decode. It is the photo's fault, not a fault of ours: a caller may answer it as a bad photo, as it
 * answers {@code ImageRefusedException} from the image store. The adapter counts the refusal
 * where it throws this, so a caller that answers it does not count it again.
 */
public final class UnreadableImageException extends IllegalArgumentException {

    /** A refusal the adapter decided on without a decode failure: no reader, or a declared pixel count past its limit. */
    public UnreadableImageException(String message) {
        super(message);
    }

    public UnreadableImageException(String message, Throwable cause) {
        super(message, cause);
    }
}
