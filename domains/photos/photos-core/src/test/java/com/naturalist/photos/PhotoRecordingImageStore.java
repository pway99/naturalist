package com.naturalist.photos;

import com.naturalist.data.FileName;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.ImageVariant;
import com.naturalist.observation.StoredImage;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.TestDirectories;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * An {@link ImageStore} that delegates to a real filesystem one under a fresh directory and records what was stored
 * and what was deleted.
 */
final class PhotoRecordingImageStore implements ImageStore {

    final Path root;
    private final ImageStore delegate;
    final List<FileName> stored = new ArrayList<>();
    final List<FileName> deleted = new ArrayList<>();
    /** When set, thrown by every delete after it is recorded, as a store that cannot remove a file. */
    RuntimeException deleteFailure;

    PhotoRecordingImageStore(String directoryName) {
        try {
            this.root = TestDirectories.create(directoryName);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        this.delegate = new FilesystemImageStore(root, Resilience.noOp());
    }

    @Override
    public FileName store(String space, ImageUpload upload) {
        FileName name = delegate.store(space, upload);
        stored.add(name);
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
        deleted.add(name);
        if (deleteFailure != null) {
            throw deleteFailure;
        }
        delegate.delete(space, name);
    }

    @Override
    public void move(String fromSpace, String toSpace, FileName name) {
        delegate.move(fromSpace, toSpace, name);
    }
}
