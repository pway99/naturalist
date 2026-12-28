package com.naturalist.observation;

import com.naturalist.data.FileName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Observer;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.TestDirectories;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

/**
 * The shared stand-in for the {@link ImageStore} port, for every test: no test writes its own. It is a real
 * {@link FilesystemImageStore} over a fresh directory of its own ({@link TestDirectories}), so an upload is stripped,
 * scaled and refused exactly as in production. Around that it keeps what it was asked ({@link #stored},
 * {@link #deleted}, {@link #uploads}, {@link #calls}) and shows what it holds ({@link #files}, {@link #held}).
 *
 * <p>A test that needs a store that cannot write or delete says so ({@link #failStores}, {@link #failNextStore},
 * {@link #failDeletes}), until {@link #recover}. One that needs something to happen in the middle of a call, as another
 * request would, hands it over ({@link #afterStore}, {@link #beforeDelete}).
 *
 * <p>It checks the port's arguments as the store it wraps does, before anything is kept: a call with a bad argument is
 * refused and is not one of {@link #calls}.
 */
public final class ImageStoreMock implements ImageStore {

    private static final Observer observer = Observer.forClass(ImageStoreMock.class);

    private final Path root;
    private final ImageStore delegate;
    private final List<FileName> stored = new CopyOnWriteArrayList<>();
    private final List<FileName> deleted = new CopyOnWriteArrayList<>();
    private final List<ImageUpload> uploads = new CopyOnWriteArrayList<>();
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private final AtomicReference<RuntimeException> nextStoreFailure = new AtomicReference<>();
    private volatile @Nullable RuntimeException storeFailure;
    private volatile @Nullable RuntimeException deleteFailure;
    private volatile Runnable afterStore = () -> {
    };
    private volatile Runnable beforeDelete = () -> {
    };

    public ImageStoreMock() {
        try {
            this.root = TestDirectories.create("image-store-mock");
        } catch (IOException e) {
            observer.noticeError("constructor", "directoryCreate", e, Handling.WRAPPED);
            throw new UncheckedIOException(e);
        }
        this.delegate = new FilesystemImageStore(root, Resilience.noOp());
    }

    /** Fails every store with {@code failure} until {@link #recover}, as a full write bulkhead does. Nothing is written. */
    public ImageStoreMock failStores(RuntimeException failure) {
        observer.arguments("failStores", i -> i
                .notNull(failure, "failure"))
                .throwWhenInvalid();
        storeFailure = failure;
        return this;
    }

    /** Fails the next store alone with {@code failure}; the one after it stores. Nothing is written for the failed one. */
    public ImageStoreMock failNextStore(RuntimeException failure) {
        observer.arguments("failNextStore", i -> i
                .notNull(failure, "failure"))
                .throwWhenInvalid();
        nextStoreFailure.set(failure);
        return this;
    }

    /** Fails every delete with {@code failure} until {@link #recover}, as a read-only disk does. The file stays. */
    public ImageStoreMock failDeletes(RuntimeException failure) {
        observer.arguments("failDeletes", i -> i
                .notNull(failure, "failure"))
                .throwWhenInvalid();
        deleteFailure = failure;
        return this;
    }

    /** Stores and deletes again: forgets every failure set. A test that shares its store calls it in a {@code finally}. */
    public ImageStoreMock recover() {
        nextStoreFailure.set(null);
        storeFailure = null;
        deleteFailure = null;
        return this;
    }

    /** Runs {@code action} after each store, once the photo is written and before the caller has its name. */
    public ImageStoreMock afterStore(Runnable action) {
        observer.arguments("afterStore", i -> i
                .notNull(action, "action"))
                .throwWhenInvalid();
        afterStore = action;
        return this;
    }

    /** Runs {@code action} before each delete, while the file is still there, whether or not the delete then fails. */
    public ImageStoreMock beforeDelete(Runnable action) {
        observer.arguments("beforeDelete", i -> i
                .notNull(action, "action"))
                .throwWhenInvalid();
        beforeDelete = action;
        return this;
    }

    /** The name of every photo stored, oldest first. A refused or failed store is not one. */
    public List<FileName> stored() {
        return List.copyOf(stored);
    }

    /** The upload behind each of {@link #stored}, as the caller handed it over, before the store stripped it. */
    public List<ImageUpload> uploads() {
        return List.copyOf(uploads);
    }

    /** Every name a delete succeeded for, oldest first, held or not: deleting a missing file is no error. */
    public List<FileName> deleted() {
        return List.copyOf(deleted);
    }

    /**
     * Every call but a read, in order, refused and failed ones included: {@code "requireStorable"},
     * {@code "store <space>"}, {@code "delete <space>"} and {@code "move <from> <to>"}.
     */
    public List<String> calls() {
        return List.copyOf(calls);
    }

    /** Every file the store holds, photos and tiles, in every space. */
    public List<Path> files() {
        return filesUnder("files", root, Integer.MAX_VALUE);
    }

    /** The photos {@code space} holds, without their tiles; empty when nothing was ever stored there. */
    public List<FileName> held(String space) {
        observer.arguments("held", i -> i
                .notBlank(space, "space"))
                .throwWhenInvalid();
        Path directory = root.resolve(space);
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        return filesUnder("held", directory, 1).stream()
                .map(file -> FileName.of(file.getFileName().toString()))
                .toList();
    }

    @Override
    public FileName store(String space, ImageUpload upload) {
        observer.arguments("store", i -> i
                .notBlank(space, "space")
                .valueObject(upload, "upload"))
                .throwWhenInvalid();
        calls.add("store " + space);
        RuntimeException next = nextStoreFailure.getAndSet(null);
        RuntimeException failure = next != null ? next : storeFailure;
        observer.state("store", i -> i
                .isTrue(failure == null, "writable"))
                .throwWhenInvalid(() -> failure);
        FileName name = delegate.store(space, upload);
        stored.add(name);
        uploads.add(upload);
        afterStore.run();
        return name;
    }

    @Override
    public Optional<StoredImage> read(String space, FileName name, ImageVariant variant) {
        observer.arguments("read", i -> i
                .notBlank(space, "space")
                .namedValue(name, "name")
                .notNull(variant, "variant"))
                .throwWhenInvalid();
        return delegate.read(space, name, variant);
    }

    @Override
    public void requireStorable(ImageUpload upload) {
        observer.arguments("requireStorable", i -> i
                .valueObject(upload, "upload"))
                .throwWhenInvalid();
        calls.add("requireStorable");
        delegate.requireStorable(upload);
    }

    @Override
    public void delete(String space, FileName name) {
        observer.arguments("delete", i -> i
                .notBlank(space, "space")
                .namedValue(name, "name"))
                .throwWhenInvalid();
        calls.add("delete " + space);
        beforeDelete.run();
        RuntimeException failure = deleteFailure;
        observer.state("delete", i -> i
                .isTrue(failure == null, "deletable"))
                .throwWhenInvalid(() -> failure);
        delegate.delete(space, name);
        deleted.add(name);
    }

    @Override
    public void move(String fromSpace, String toSpace, FileName name) {
        observer.arguments("move", i -> i
                .notBlank(fromSpace, "fromSpace")
                .notBlank(toSpace, "toSpace")
                .namedValue(name, "name"))
                .throwWhenInvalid();
        calls.add("move " + fromSpace + " " + toSpace);
        delegate.move(fromSpace, toSpace, name);
    }

    private static List<Path> filesUnder(String method, Path directory, int depth) {
        try (Stream<Path> walk = Files.walk(directory, depth)) {
            return walk.filter(Files::isRegularFile).sorted().toList();
        } catch (IOException e) {
            observer.noticeError(method, "fileWalk", e, Handling.WRAPPED);
            throw new UncheckedIOException(e);
        }
    }
}
