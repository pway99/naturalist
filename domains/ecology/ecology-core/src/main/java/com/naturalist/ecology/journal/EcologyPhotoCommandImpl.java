package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageUpload;
import com.naturalist.photos.PhotoCommand;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.Visibility;
import com.naturalist.resilience.BulkheadFullException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Attaches photographs to a naturalist's own sightings, tags which participants each shows, and removes them. An upload
 * is stored once, in the photos domain ({@link PhotoCommand}: metadata stripped, private to the naturalist), and only
 * then is the row referring to it written; if the row is refused or its insert fails the stored photo is released. A
 * removed photo is released after its row is gone. A photo showing an organism may be submitted for review, to appear on
 * that organism's public page; nothing here publishes it.
 */
@DomainService
class EcologyPhotoCommandImpl implements JournalCommand.PhotoCommand {

    private static final Observer observer = Observer.forClass(EcologyPhotoCommandImpl.class);
    private final JournalRepository.SightingRepository sightings;
    private final JournalRepository.SightingPhotoRepository photos;
    private final PhotoCommand photoStore;

    EcologyPhotoCommandImpl(JournalRepository.SightingRepository sightings,
                            JournalRepository.SightingPhotoRepository photos, PhotoCommand photoStore) {
        this.sightings = Objects.requireNonNull(sightings, "sightings");
        this.photos = Objects.requireNonNull(photos, "photos");
        this.photoStore = Objects.requireNonNull(photoStore, "photoStore");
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
        // the naturalist's own photo, private to them; the photos domain strips it and refuses one that is no image
        PhotoId stored = photoStore.store(owning.observedBy(), upload, Visibility.PRIVATE);
        SightingPhoto photo = new SightingPhoto(SightingPhotoId.create(), owning.id(), Instant.now(), stored, shows,
                null);
        try {
            methodObserver.state(s -> s.namedEntity(photo, "photo")).throwWhenInvalid();
        } catch (InvariantViolationException refused) {
            // Already counted by the state check: only undo the store, do not notice it again.
            throw releaseStored(methodObserver, stored, refused);
        }
        try {
            photos.insert(photo);
        } catch (RuntimeException e) {
            methodObserver.noticeError("photoInsert", e, Handling.RETHROWN);
            throw releaseStored(methodObserver, stored, e);
        }
        return photo.id();
    }

    @Override
    public void remove(NaturalistName viewer, SightingPhotoId photoId) {
        MethodObserver methodObserver = observer.forMethod("remove");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(photoId, "photoId"))
                .throwWhenInvalid();
        // a photo is its sighting's: it is the viewer's when its sighting is, and a missing one is the same answer
        SightingPhoto photo = EcologyEntries.found(methodObserver, photos.getByName(photoId));
        methodObserver.state(s -> s.namedEntity(photo, "photo")).throwWhenInvalid(EntryNotFoundException::new);
        EcologyEntries.ownedBy(methodObserver, sightings.getByName(photo.sightingId()), Sighting::observedBy,
                viewer);
        photos.delete(photoId);
        // a shared photo stays stored and public: its organism's public page refers to the same photo
        if (photo.share() != null && photo.share().status() == ShareStatus.SHARED) {
            return;
        }
        try {
            photoStore.release(photo.photo());
        } catch (RuntimeException releaseFailure) {
            // the row is gone, so no journal page shows the photo: the stored photo is left, counted
            methodObserver.noticeError("photoRelease", releaseFailure, Handling.SWALLOWED);
        }
    }

    @Override
    public void tag(NaturalistName viewer, SightingId sightingId, SightingPhotoId photoId, List<EntityRef> shows) {
        MethodObserver methodObserver = observer.forMethod("tag");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(sightingId, "sightingId")
                .entityId(photoId, "photoId")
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
        // the organism the photo is submitted or shared for stays shown; a returned share for a dropped one goes
        methodObserver
                .state(s -> s.isTrue(photo.keepsShareSubject(shows), "shareSubjectKept"))
                .throwWhenInvalid(ShareSubjectRemovedException::new);
        SightingPhoto retagged = photo.retag(List.copyOf(shows));
        methodObserver
                .state(s -> s
                        .isTrue(EcologyEntries.participantSubjects(sighting).containsAll(shows), "tagsAreParticipants")
                        .namedEntity(retagged, "retagged"))
                .throwWhenInvalid();
        photos.update(retagged);
    }

    @Override
    public void submit(NaturalistName viewer, SightingPhotoId photoId, EntityRef subject) {
        MethodObserver methodObserver = observer.forMethod("submit");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(photoId, "photoId")
                .valueObject(subject, "subject"))
                .throwWhenInvalid();
        // a photo is its sighting's: it is the viewer's when its sighting is, and a missing one is the same answer
        SightingPhoto photo = EcologyEntries.found(methodObserver, photos.getByName(photoId));
        methodObserver.state(s -> s.namedEntity(photo, "photo")).throwWhenInvalid(EntryNotFoundException::new);
        EcologyEntries.ownedBy(methodObserver, sightings.getByName(photo.sightingId()), Sighting::observedBy,
                viewer);
        // a share under review or already shared stays as it is; a returned one may go in again
        PhotoShare current = photo.share();
        SightingPhoto submitted = photo.withShare(PhotoShare.submitted(subject, Instant.now()));
        methodObserver
                .state(s -> s
                        .isTrue(photo.shows().contains(subject), "subjectShown")
                        .isTrue(current == null || current.status() == ShareStatus.RETURNED, "notAlreadySubmitted")
                        .namedEntity(submitted, "submitted"))
                .throwWhenInvalid();
        photos.update(submitted);
    }

    /**
     * Releases the stored photo after {@code cause} refused or failed its row; returns {@code cause} to rethrow. A
     * failed release leaves the photo stored, so it is counted before it rides along as suppressed.
     */
    private <E extends RuntimeException> E releaseStored(MethodObserver methodObserver, PhotoId stored, E cause) {
        try {
            photoStore.release(stored);
        } catch (RuntimeException releaseFailure) {
            methodObserver.noticeError("photoRelease", releaseFailure, Handling.SWALLOWED);
            cause.addSuppressed(releaseFailure);
        }
        return cause;
    }
}
