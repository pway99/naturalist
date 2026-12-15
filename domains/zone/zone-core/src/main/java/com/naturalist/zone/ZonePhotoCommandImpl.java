package com.naturalist.zone;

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
import com.naturalist.resilience.BulkheadFullException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Adds photos to a naturalist's own zone and removes them. The owner is checked before any file is stored. An upload's
 * metadata is stripped, it is stored through the {@link ImageStore} (which sizes the photo and its tile), and only then
 * is the row written; if the row is refused or its insert fails the stored file is deleted. A removed photo's file is
 * deleted after its row is gone.
 */
@DomainService
class ZonePhotoCommandImpl implements ZoneCommand.PhotoCommand {

    private static final Observer observer = Observer.forClass(ZonePhotoCommandImpl.class);
    private final ZoneRepository.InfoRepository infos;
    private final ZoneRepository.PhotoRepository photos;
    private final ImageStore imageStore;

    ZonePhotoCommandImpl(ZoneRepository.InfoRepository infos, ZoneRepository.PhotoRepository photos,
                         ImageStore imageStore) {
        this.infos = Objects.requireNonNull(infos, "infos");
        this.photos = Objects.requireNonNull(photos, "photos");
        this.imageStore = Objects.requireNonNull(imageStore, "imageStore");
    }

    @Override
    public List<ZonePhotoId> addAll(NaturalistName owner, ZoneId zone, LocalDate takenOn, List<ImageUpload> uploads) {
        MethodObserver methodObserver = observer.forMethod("addAll");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .entityId(zone, "zone")
                .notNull(takenOn, "takenOn")
                .valueObjectCollection(uploads, "uploads"))
                .throwWhenInvalid();
        ZoneOwnership.owned(methodObserver, infos.getByName(zone), owner);
        List<ZonePhotoId> stored = new ArrayList<>();
        for (ImageUpload upload : uploads) {
            try {
                stored.add(store(methodObserver, zone, takenOn, upload));
            } catch (BulkheadFullException busy) {
                // the store's write cap is full: this photo is skipped, the naturalist is told
                methodObserver.refused("notBusy")
                        .observe(Level.WARN);
            } catch (RuntimeException unstorable) {
                // the photo was refused (the store, or an upload that strips to no image; ImageRefusedException is
                // one) or failed (the store could not write it, its row could not be inserted): any stored file is
                // already discarded, the zone is kept, the others still go in and this one is reported skipped
                methodObserver.noticeError("photoStore", unstorable, Handling.SWALLOWED);
            }
        }
        return stored;
    }

    private ZonePhotoId store(MethodObserver methodObserver, ZoneId zone, LocalDate takenOn, ImageUpload upload) {
        // A strip can leave an upload that was not really an image with no image at all.
        ImageUpload stripped = upload.withoutMetadata();
        methodObserver.state(s -> s.valueObject(stripped, "strippedUpload")).throwWhenInvalid();

        FileName stored = imageStore.store(ZoneSettings.IMAGE_SPACE, stripped);
        ZonePhoto photo = new ZonePhoto(ZonePhotoId.create(), zone, takenOn, Instant.now(), stored);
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
    public void remove(NaturalistName owner, ZoneId zone, ZonePhotoId photoId) {
        MethodObserver methodObserver = observer.forMethod("remove");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .entityId(zone, "zone")
                .entityId(photoId, "photo"))
                .throwWhenInvalid();
        ZoneOwnership.owned(methodObserver, infos.getByName(zone), owner);
        // a photo reached through another zone's address is no photo of that zone, and a missing one is the same answer
        Optional<ZonePhoto> found = photos.getByName(photoId);
        methodObserver
                .state(s -> s.isPresent(found, "photoFound"))
                .throwWhenInvalid(NotZoneOwnerException::new);
        ZonePhoto photo = found.get();
        methodObserver
                .state(s -> s.isTrue(zone.equals(photo.zone()), "photoOfZone"))
                .throwWhenInvalid(NotZoneOwnerException::new);
        photos.delete(photoId);
        try {
            imageStore.delete(ZoneSettings.IMAGE_SPACE, photo.resourceName());
        } catch (RuntimeException deleteFailure) {
            methodObserver.noticeError("fileDelete", deleteFailure, Handling.SWALLOWED);
        }
    }

    /**
     * Deletes the stored file after {@code cause} refused or failed the photo; returns {@code cause} to rethrow.
     * A failed delete leaves the file on disk, so it is counted before it rides along as suppressed.
     */
    private <E extends RuntimeException> E discardStored(MethodObserver methodObserver, FileName stored, E cause) {
        try {
            imageStore.delete(ZoneSettings.IMAGE_SPACE, stored);
        } catch (RuntimeException deleteFailure) {
            methodObserver.noticeError("fileDelete", deleteFailure, Handling.SWALLOWED);
            cause.addSuppressed(deleteFailure);
        }
        return cause;
    }
}
