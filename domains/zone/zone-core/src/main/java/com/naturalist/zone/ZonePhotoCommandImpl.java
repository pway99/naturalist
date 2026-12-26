package com.naturalist.zone;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageUpload;
import com.naturalist.photos.PhotoCommand;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.Visibility;
import com.naturalist.resilience.BulkheadFullException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.naturalist.observability.Rules.only;

/**
 * Adds photos to a naturalist's own zone and removes them. The owner is checked before any photo is stored. An upload
 * is stored once, in the photos domain ({@link PhotoCommand}: metadata stripped, owned by the zone's owner, public
 * while the zone is shared with everyone and private otherwise), and only then is the row referring to it written;
 * if the row is refused or its insert fails the stored photo is released. A removed photo is released after its row
 * is gone.
 */
@DomainService
class ZonePhotoCommandImpl implements ZoneCommand.PhotoCommand {

    private static final Observer observer = Observer.forClass(ZonePhotoCommandImpl.class);
    private final ZoneRepository.InfoRepository infos;
    private final ZoneRepository.PhotoRepository photos;
    private final PhotoCommand photoStore;

    ZonePhotoCommandImpl(ZoneRepository.InfoRepository infos, ZoneRepository.PhotoRepository photos,
                         PhotoCommand photoStore) {
        this.infos = infos;
        this.photos = photos;
        this.photoStore = photoStore;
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
        Optional<ZoneInfo> found = infos.getByName(zone);
        methodObserver.state(s -> s
                .isPresent(found, "zoneFound")
                .when(found.isPresent(), c -> c
                        .isTrue(owner.equals(found.get().owner()), "ownedByCaller")))
                .throwWhenInvalid(NotZoneOwnerException::new);
        ZoneInfo owned = found.get();
        // a photo of a zone shared with everyone is as visible as the zone
        Visibility visibility = owned.sharing() == ZoneSharing.EVERYONE ? Visibility.PUBLIC : Visibility.PRIVATE;
        List<ZonePhotoId> stored = new ArrayList<>();
        for (ImageUpload upload : uploads) {
            try {
                stored.add(store(methodObserver, owner, zone, takenOn, upload, visibility));
            } catch (BulkheadFullException busy) {
                // the store's write cap is full: this photo is skipped, the naturalist is told
                methodObserver.refused("notBusy")
                        .observe(Level.WARN);
            } catch (RuntimeException unstorable) {
                // the photo was refused (the store, or an upload that strips to no image; ImageRefusedException is
                // one) or failed (the store could not write it, its row could not be inserted): any stored file is
                // already released, the zone is kept, the others still go in and this one is reported skipped
                methodObserver.noticeError("photoStore", unstorable, Handling.SWALLOWED);
            }
        }
        return stored;
    }

    private ZonePhotoId store(MethodObserver methodObserver, NaturalistName owner, ZoneId zone, LocalDate takenOn,
                              ImageUpload upload, Visibility visibility) {
        // the owner's own photo, as visible as the zone; the photos domain strips it and refuses one that is no image
        PhotoId stored = photoStore.store(owner, upload, visibility);
        ZonePhoto photo = new ZonePhoto(ZonePhotoId.create(), zone, takenOn, Instant.now(), stored);
        // a refused photo is not left in the store: it is undone before the refusal is thrown
        methodObserver.state(s -> s
                .namedEntity(photo, "photo"))
                .throwWhenInvalid((scope, violations) -> releaseStored(methodObserver, stored,
                        new InvariantViolationException(scope, violations)));
        try {
            photos.insert(photo);
        } catch (RuntimeException e) {
            methodObserver.noticeError("photoInsert", e, Handling.RETHROWN);
            throw releaseStored(methodObserver, stored, e);
        }
        return photo.id();
    }

    @Override
    public void remove(NaturalistName owner, ZoneId zone, ZonePhotoId photoId) {
        MethodObserver methodObserver = observer.forMethod("remove");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .entityId(zone, "zone")
                .entityId(photoId, "photoId"))
                .throwWhenInvalid();
        Optional<ZoneInfo> foundZone = infos.getByName(zone);
        methodObserver.state(s -> s
                .isPresent(foundZone, "zoneFound")
                .when(foundZone.isPresent(), c -> c
                        .isTrue(owner.equals(foundZone.get().owner()), "ownedByCaller")))
                .throwWhenInvalid(NotZoneOwnerException::new);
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
        // a row that names no valid photo is removed all the same, so its owner is rid of it: counted, nothing to release
        if (methodObserver
                .state(s -> s.namedEntity(photo, "photo", only(ZonePhoto::photo)))
                .observe(Level.WARN)
                .isNotValid()) {
            return;
        }
        try {
            photoStore.release(photo.photo());
        } catch (RuntimeException releaseFailure) {
            // the row is gone, so the gallery no longer shows the photo: the stored photo is left, counted
            methodObserver.noticeError("photoRelease", releaseFailure, Handling.SWALLOWED);
        }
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
