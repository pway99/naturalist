package com.naturalist.observation;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.function.Consumer;

/**
 * An image found in an {@link ImageStore}: its media type, its size in bytes, and a way to open
 * its content. The media type is sniffed from the leading bytes (JPEG, PNG or WebP magic),
 * falling back to the file name's extension when they are not a recognised image. Read-side
 * transport: its invariants say what a consumer needs before it serves the image (a media type, a
 * size that is not negative, a way to open it).
 *
 * <p>The content is not held: a photo may be {@link ImageUpload#MAX_BYTES}, so a server streams it
 * from {@link Content#open()} to the client instead of buffering it, and the heap a read costs does
 * not grow with how many are being served (PL-16). Each {@code open} is a fresh stream the caller
 * closes.
 */
public record StoredImage(String mediaType, Long size, Content content) implements ValueObject {

    private static final Observer observer = Observer.forClass(StoredImage.class);

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(mediaType, "mediaType")
                .atLeast(size, 0L, "size")
                .notNull(content, "content");
    }

    /** Opens the stored bytes. The image may have been deleted since the read that found it. */
    @FunctionalInterface
    public interface Content {
        InputStream open() throws IOException;
    }

    /**
     * Every byte, in the heap. For checks over one image (tests, metadata assertions); never for
     * serving, which streams {@link #content()}.
     */
    public byte[] readAllBytes() {
        MethodObserver methodObserver = observer.forMethod("readAllBytes");
        methodObserver.state(s -> s.notNull(content, "content")).throwWhenInvalid();
        try (InputStream in = content.open()) {
            return in.readAllBytes();
        } catch (IOException e) {
            methodObserver.noticeError("streamRead", e, Handling.WRAPPED);
            throw new UncheckedIOException(e);
        }
    }
}
