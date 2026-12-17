package com.naturalist.ecology.console;

import com.naturalist.data.FileName;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.ImageVariant;
import com.naturalist.observation.StoredImage;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * The slice's image store: a real one, whose {@link #store} throws {@link #storeFailure} while a test has set it (a
 * full write bulkhead, a timed-out write). A test that sets it clears it in a {@code finally}: the store is shared.
 */
final class JournalTestImageStore implements ImageStore {

    private final ImageStore delegate;
    volatile @Nullable RuntimeException storeFailure;

    JournalTestImageStore(ImageStore delegate) {
        this.delegate = delegate;
    }

    @Override
    public FileName store(String space, ImageUpload upload) {
        RuntimeException failure = storeFailure;
        if (failure != null) {
            throw failure;
        }
        return delegate.store(space, upload);
    }

    @Override
    public Optional<StoredImage> read(String space, FileName name, ImageVariant variant) {
        return delegate.read(space, name, variant);
    }

    @Override
    public void requireStorable(ImageUpload upload) {
        delegate.requireStorable(upload);
    }

    @Override
    public void delete(String space, FileName name) {
        delegate.delete(space, name);
    }

    @Override
    public void move(String fromSpace, String toSpace, FileName name) {
        delegate.move(fromSpace, toSpace, name);
    }
}
