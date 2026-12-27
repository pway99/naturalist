package com.naturalist.photos;

import com.naturalist.data.FileName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Stores each photo once, in the {@value PhotoSettings#IMAGE_SPACE} image space. An upload's metadata is stripped, it
 * is stored through the {@link ImageStore} (which sizes the photo and its tile), and only then is the row written; if
 * the row is refused or its insert fails the stored file is deleted. A released photo's file is deleted after its row
 * is gone. No owner is checked here: the domain that holds the {@link PhotoId} decides who may store, publish or
 * release.
 */
@DomainService
class PhotoCommandImpl implements PhotoCommand {

    private static final Observer observer = Observer.forClass(PhotoCommandImpl.class);
    private final PhotoRepository photos;
    private final ImageStore imageStore;

    PhotoCommandImpl(PhotoRepository photos, ImageStore imageStore) {
        this.photos = photos;
        this.imageStore = imageStore;
    }

    @Override
    public PhotoId store(@Nullable NaturalistName owner, ImageUpload upload, Visibility visibility) {
        MethodObserver methodObserver = observer.forMethod("store");
        methodObserver.arguments(i -> i
                .entityNameOrNull(owner, "owner")
                .valueObject(upload, "upload")
                .notNull(visibility, "visibility")
                .isTrue(owner != null || visibility == Visibility.PUBLIC, "ownedOrPublic"))
                .throwWhenInvalid();
        // A strip can leave an upload that was not really an image with no image at all.
        ImageUpload stripped = upload.withoutMetadata();
        methodObserver.state(s -> s
                .valueObject(stripped, "strippedUpload"))
                .throwWhenInvalid();

        FileName stored = imageStore.store(PhotoSettings.IMAGE_SPACE, stripped);
        Photo photo = new Photo(PhotoId.create(), owner, Instant.now(), stored, visibility);
        // a refused photo is not left in the store: it is undone before the refusal is thrown
        methodObserver.state(s -> s
                .namedEntity(photo, "photo"))
                .throwWhenInvalid((scope, violations) -> discardStored(methodObserver, stored,
                        new InvariantViolationException(scope, violations)));
        try {
            photos.insert(photo);
        } catch (RuntimeException e) {
            methodObserver.noticeError("photoInsert", e, Handling.RETHROWN);
            throw discardStored(methodObserver, stored, e);
        }
        return photo.id();
    }

    @Override
    public void publish(PhotoId id) {
        MethodObserver methodObserver = observer.forMethod("publish");
        methodObserver.arguments(i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        Optional<Photo> found = photos.getByName(id);
        methodObserver.state(s -> s
                .isPresent(found, "photoFound"))
                .throwWhenInvalid();
        Photo photo = found.get();
        if (photo.visibility() == Visibility.PUBLIC) {
            return;
        }
        Photo published = photo.published();
        methodObserver.state(s -> s
                .namedEntity(published, "published"))
                .throwWhenInvalid();
        photos.update(published);
    }

    @Override
    public void setVisibility(Set<PhotoId> ids, Visibility visibility) {
        MethodObserver methodObserver = observer.forMethod("setVisibility");
        methodObserver.arguments(i -> i
                .identifierSet(ids, "ids")
                .notNull(visibility, "visibility"))
                .throwWhenInvalid();
        if (ids.isEmpty()) {
            return;
        }
        List<Photo> found = photos.getByEntityNameSet(ids);
        // a photo released since the caller read its id has nothing to change: counted at INFO, the rest still change
        methodObserver.state(s -> s
                .isTrue(found.size() == ids.size(), "photosFound"))
                .observe(Level.INFO);
        List<Photo> changed = found.stream()
                .filter(photo -> photo.visibility() != visibility)
                .map(photo -> photo.withVisibility(visibility))
                // an ownerless catalogue photo cannot be private: left as it is, counted at WARN
                .filter(methodObserver.validState(Level.WARN, (s, photo) -> s
                        .namedEntity(photo, "photo")))
                .toList();
        for (Photo photo : changed) {
            try {
                photos.update(photo);
            } catch (RuntimeException e) {
                methodObserver.noticeError("photoUpdate", e, Handling.RETHROWN);
                throw e;
            }
        }
    }

    @Override
    public void release(PhotoId id) {
        MethodObserver methodObserver = observer.forMethod("release");
        methodObserver.arguments(i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        Optional<Photo> found = photos.getByName(id);
        // already released, or never stored: nothing to let go, counted at INFO
        if (methodObserver.state(s -> s
                .isPresent(found, "photoFound"))
                .observe(Level.INFO)
                .isNotValid()) {
            return;
        }
        photos.delete(id);
        // a stored row that is not valid is counted and its file left alone: the row is gone either way
        if (methodObserver.state(s -> s
                .namedEntity(found.get(), "photo"))
                .observe(Level.WARN)
                .isNotValid()) {
            return;
        }
        try {
            imageStore.delete(PhotoSettings.IMAGE_SPACE, found.get().file());
        } catch (RuntimeException deleteFailure) {
            // the row is gone, so no page shows the photo: the file is left on disk, counted
            methodObserver.noticeError("fileDelete", deleteFailure, Handling.SWALLOWED);
        }
    }

    @Override
    public void releaseAll(Set<PhotoId> ids) {
        MethodObserver methodObserver = observer.forMethod("releaseAll");
        methodObserver.arguments(i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        if (ids.isEmpty()) {
            return;
        }
        List<Photo> found = photos.getByEntityNameSet(ids);
        // a photo already released, or never stored, has nothing to let go: counted at INFO, the rest still go
        methodObserver.state(s -> s
                .isTrue(found.size() == ids.size(), "photosFound"))
                .observe(Level.INFO);
        Set<PhotoId> foundIds = found.stream().map(Photo::id).collect(Collectors.toSet());
        methodObserver.state(s -> s
                .identifierSet(foundIds, "foundIds"))
                .throwWhenInvalid();
        photos.deleteAll(foundIds);
        // a stored row that is not valid is counted and its file left alone: its row went with the others
        List<Photo> valid = found.stream()
                .filter(methodObserver.validState(Level.WARN, (s, photo) -> s.namedEntity(photo, "photo")))
                .toList();
        for (Photo photo : valid) {
            try {
                imageStore.delete(PhotoSettings.IMAGE_SPACE, photo.file());
            } catch (RuntimeException deleteFailure) {
                // the row is gone, so no page shows the photo: the file is left on disk, counted, and the rest go
                methodObserver.noticeError("fileDelete", deleteFailure, Handling.SWALLOWED);
            }
        }
    }

    /**
     * Deletes the stored file after {@code cause} refused or failed the photo; returns {@code cause} to rethrow.
     * A failed delete leaves the file on disk, so it is counted before it rides along as suppressed.
     */
    private <E extends RuntimeException> E discardStored(MethodObserver methodObserver, FileName stored, E cause) {
        try {
            imageStore.delete(PhotoSettings.IMAGE_SPACE, stored);
        } catch (RuntimeException deleteFailure) {
            methodObserver.noticeError("fileDelete", deleteFailure, Handling.SWALLOWED);
            cause.addSuppressed(deleteFailure);
        }
        return cause;
    }
}
