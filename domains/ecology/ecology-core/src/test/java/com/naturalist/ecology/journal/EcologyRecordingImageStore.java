package com.naturalist.ecology.journal;

import com.naturalist.data.FileName;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.ImageVariant;
import com.naturalist.observation.StoredImage;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * An {@link ImageStore} that delegates to a real one and records what was stored and what was deleted; a test may set
 * {@link #storeFailure} to make every store throw it, and {@link #deleteFailure} to make every delete throw it; and
 * {@link #afterStore} or {@link #beforeDelete} to run something once, after the next store or before the next delete.
 */
final class EcologyRecordingImageStore implements ImageStore {

    private final ImageStore delegate;
    final List<FileName> stored = new ArrayList<>();
    final List<FileName> deleted = new ArrayList<>();
    RuntimeException storeFailure;
    RuntimeException deleteFailure;
    Runnable afterStore;
    Runnable beforeDelete;

    EcologyRecordingImageStore(ImageStore delegate) {
        this.delegate = delegate;
    }

    @Override
    public FileName store(String space, ImageUpload upload) {
        if (storeFailure != null) {
            throw storeFailure;
        }
        FileName name = delegate.store(space, upload);
        stored.add(name);
        if (afterStore != null) {
            Runnable once = afterStore;
            afterStore = null;
            once.run();
        }
        return name;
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
        if (beforeDelete != null) {
            Runnable once = beforeDelete;
            beforeDelete = null;
            once.run();
        }
        if (deleteFailure != null) {
            throw deleteFailure;
        }
        deleted.add(name);
        delegate.delete(space, name);
    }

    @Override
    public void move(String fromSpace, String toSpace, FileName name) {
        delegate.move(fromSpace, toSpace, name);
    }
}
