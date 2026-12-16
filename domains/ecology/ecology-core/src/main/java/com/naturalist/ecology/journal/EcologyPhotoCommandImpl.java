package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.resilience.BulkheadFullException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Attaches photographs to a naturalist's own sightings, tags which participants each shows, and removes them. An upload's metadata is stripped, it
 * is stored through the {@link ImageStore} (which sizes the photo and its tile), and only then is the row
 * written; if the row is refused or its insert fails the stored file is deleted. A removed photo's file is
 * deleted after its row is gone.
 */
@DomainService
class EcologyPhotoCommandImpl implements JournalCommand.PhotoCommand {

    private static final Observer observer = Observer.forClass(EcologyPhotoCommandImpl.class);
    private final JournalRepository.SightingRepository sightings;
    private final JournalRepository.SightingPhotoRepository photos;
    private final ImageStore imageStore;

    EcologyPhotoCommandImpl(JournalRepository.SightingRepository sightings,
                            JournalRepository.SightingPhotoRepository photos, ImageStore imageStore) {
        this.sightings = Objects.requireNonNull(sightings, "sightings");
        this.photos = Objects.requireNonNull(photos, "photos");
        this.imageStore = Objects.requireNonNull(imageStore, "imageStore");
    }

    @Override
    public SightingPhotoId add(NaturalistName viewer, SightingId sighting, ImageUpload upload) {
        MethodObserver methodObserver = observer.forMethod("add");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(sighting, "sighting")
                .valueObject(upload, "upload"))
                .throwWhenInvalid();
        Sighting owning = EcologyEntries.ownedBy(methodObserver, sightings.getByName(sighting),
                Sighting::observedBy, viewer);
        return store(methodObserver, owning, upload);
    }

    @Override
    public List<SightingPhotoId> addAll(NaturalistName viewer, SightingId sighting, List<ImageUpload> uploads) {
        MethodObserver methodObserver = observer.forMethod("addAll");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(sighting, "sighting")
                .valueObjectCollection(uploads, "uploads"))
                .throwWhenInvalid();
        Sighting owning = EcologyEntries.ownedBy(methodObserver, sightings.getByName(sighting),
                Sighting::observedBy, viewer);
        List<SightingPhotoId> stored = new ArrayList<>();
        for (ImageUpload upload : uploads) {
            try {
                stored.add(store(methodObserver, owning, upload));
            } catch (InvariantViolationException unstorable) {
                // the photo was refused (the store, or an upload that strips to no image; ImageRefusedException is
                // one): any stored file is already discarded, and the others still go in
                methodObserver.noticeError("photoStore", unstorable, Handling.SWALLOWED);
            } catch (BulkheadFullException busy) {
                // the store's write cap is full: this photo is skipped, the naturalist is told
                methodObserver.refused("notBusy")
                        .observe(Level.WARN);
            }
        }
        return stored;
    }

    private SightingPhotoId store(MethodObserver methodObserver, Sighting owning, ImageUpload upload) {
        // a photo of a sighting of one organism shows it; of several, the naturalist says which
        // a stored sighting that is not well formed is counted, and its photo is left untagged
        boolean wellFormed = !methodObserver.state(s -> s.namedEntity(owning, "sighting")).observe(Level.WARN)
                .isNotValid();
        List<EntityRef> shows = wellFormed && owning.participants().size() == 1
                ? List.of(owning.participants().getFirst().subject())
                : List.of();
        return storeShowing(methodObserver, owning, upload, shows);
    }

    /**
     * Adds {@code upload} to a sighting the caller has already read and checked as the viewer's own, showing
     * {@code shows}: the sighting command's way to add the photo it identified a participant from, without reading
     * the sighting again. Refusals and failures are counted under the caller's {@code methodObserver}.
     */
    SightingPhotoId storeShowing(MethodObserver methodObserver, Sighting owning, ImageUpload upload,
                                 List<EntityRef> shows) {
        methodObserver.arguments(i -> i
                .notNull(owning, "owning")
                .valueObject(upload, "upload")
                .notNull(shows, "shows")).throwWhenInvalid();
        SightingId sighting = owning.id();
        // A strip can leave an upload that was not really an image with no image at all.
        ImageUpload stripped = upload.withoutMetadata();
        methodObserver.state(s -> s.valueObject(stripped, "strippedUpload")).throwWhenInvalid();

        FileName stored = imageStore.store(JournalSettings.IMAGE_SPACE, stripped);
        SightingPhoto photo = new SightingPhoto(SightingPhotoId.create(), sighting, Instant.now(), stored, shows);
        try {
            methodObserver.state(s -> s.namedEntity(photo, "photo")).throwWhenInvalid();
        } catch (InvariantViolationException refused) {
            // Already counted by the state check: only undo the store, do not notice it again.
            throw discardStored(methodObserver, stored, refused);
        }
        try {
            photos.insert(photo);
        } catch (RuntimeException e) {
            methodObserver.noticeError("photoInsert", e, Handling.RETHROWN);
            throw discardStored(methodObserver, stored, e);
        }
        return photo.id();
    }

    @Override
    public void remove(NaturalistName viewer, SightingPhotoId photoId) {
        MethodObserver methodObserver = observer.forMethod("remove");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(photoId, "photo"))
                .throwWhenInvalid();
        // a photo is its sighting's: it is the viewer's when its sighting is, and a missing one is the same answer
        SightingPhoto photo = EcologyEntries.found(methodObserver, photos.getByName(photoId));
        methodObserver.state(s -> s.namedEntity(photo, "photo")).throwWhenInvalid(EntryNotFoundException::new);
        EcologyEntries.ownedBy(methodObserver, sightings.getByName(photo.sightingId()), Sighting::observedBy,
                viewer);
        photos.delete(photoId);
        try {
            imageStore.delete(JournalSettings.IMAGE_SPACE, photo.resourceName());
        } catch (RuntimeException deleteFailure) {
            methodObserver.noticeError("fileDelete", deleteFailure, Handling.SWALLOWED);
        }
    }

    @Override
    public void tag(NaturalistName viewer, SightingId sightingId, SightingPhotoId photoId, List<EntityRef> shows) {
        MethodObserver methodObserver = observer.forMethod("tag");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(sightingId, "sighting")
                .entityId(photoId, "photo")
                .valueObjectCollection(shows, "shows"))
                .throwWhenInvalid();
        SightingPhoto photo = EcologyEntries.found(methodObserver, photos.getByName(photoId));
        // a photo reached through another sighting's address is no photo of that sighting
        methodObserver
                .state(s -> s
                        .namedEntity(photo, "photo")
                        .isTrue(sightingId.equals(photo.sightingId()), "photoOfSighting"))
                .throwWhenInvalid(EntryNotFoundException::new);
        Sighting sighting = EcologyEntries.ownedBy(methodObserver, sightings.getByName(photo.sightingId()),
                Sighting::observedBy, viewer);
        methodObserver.state(s -> s.namedEntity(sighting, "sighting")).throwWhenInvalid(EntryNotFoundException::new);
        SightingPhoto retagged = photo.withShows(List.copyOf(shows));
        methodObserver
                .state(s -> s
                        .isTrue(EcologyEntries.participantSubjects(sighting).containsAll(shows), "tagsAreParticipants")
                        .namedEntity(retagged, "retagged"))
                .throwWhenInvalid();
        photos.update(retagged);
    }

    /**
     * Deletes the stored file after {@code cause} refused or failed the photo; returns {@code cause} to rethrow.
     * A failed delete leaves the file on disk, so it is counted before it rides along as suppressed.
     */
    private <E extends RuntimeException> E discardStored(MethodObserver methodObserver, FileName stored, E cause) {
        try {
            imageStore.delete(JournalSettings.IMAGE_SPACE, stored);
        } catch (RuntimeException deleteFailure) {
            methodObserver.noticeError("fileDelete", deleteFailure, Handling.SWALLOWED);
            cause.addSuppressed(deleteFailure);
        }
        return cause;
    }
}
