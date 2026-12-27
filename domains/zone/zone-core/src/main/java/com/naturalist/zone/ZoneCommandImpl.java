package com.naturalist.zone;

import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.Visibility;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Adds a zone and lets its owner rename, retype and share it. The name check is one read of what the owner can see,
 * narrowed to their own zones; the repository's unique constraint stays the backstop for a race.
 *
 * <p>A zone's gallery photos are as visible as the zone: sharing it with everyone publishes them, making it private
 * makes them private again, each in one photos call. The order keeps a private zone's photos from ever being public:
 * going private, the photos change first and a failure leaves the zone shared (rethrown, the owner tries again);
 * going public, the zone changes first and a failure only leaves its tiles unserved to visitors (counted, not thrown).
 * Either way the photos are set even when the zone already had that sharing, so sharing again repairs a failed change.
 */
@DomainService
class ZoneCommandImpl implements ZoneCommand {

    private static final Observer observer = Observer.forClass(ZoneCommandImpl.class);
    private final ZoneRepository.InfoRepository repository;
    private final ZoneRepository.PhotoRepository gallery;
    private final PhotoCommand photoCommand;
    private final com.naturalist.photos.PhotoCommand photoStore;

    ZoneCommandImpl(ZoneRepository.InfoRepository repository, ZoneRepository.PhotoRepository gallery,
                    PhotoCommand photoCommand, com.naturalist.photos.PhotoCommand photoStore) {
        this.repository = repository;
        this.gallery = gallery;
        this.photoCommand = photoCommand;
        this.photoStore = photoStore;
    }

    @Override
    public PhotoCommand photos() {
        return photoCommand;
    }

    @Override
    public ZoneId add(NaturalistName owner, ZoneName name, ZoneType type) {
        MethodObserver methodObserver = observer.forMethod("add");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .namedValue(name, "name")
                .notNull(type, "type"))
                .throwWhenInvalid();
        requireNameFree(methodObserver, owner, name, null);
        ZoneInfo added = new ZoneInfo(ZoneId.create(), name, type, owner, ZoneSharing.PRIVATE);
        methodObserver.state(s -> s
                .namedEntity(added, "added"))
                .throwWhenInvalid();
        write(methodObserver, () -> repository.insert(added));
        return added.id();
    }

    @Override
    public void rename(NaturalistName owner, ZoneId zone, ZoneName name) {
        MethodObserver methodObserver = observer.forMethod("rename");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .entityId(zone, "zone")
                .namedValue(name, "name"))
                .throwWhenInvalid();
        ZoneInfo stored = owned(methodObserver, owner, zone);
        if (stored.name().equals(name)) {
            return;
        }
        requireNameFree(methodObserver, owner, name, zone);
        ZoneInfo renamed = stored.withName(name);
        methodObserver.state(s -> s
                .namedEntity(renamed, "renamed"))
                .throwWhenInvalid();
        write(methodObserver, () -> repository.update(renamed));
    }

    @Override
    public void changeType(NaturalistName owner, ZoneId zone, ZoneType type) {
        MethodObserver methodObserver = observer.forMethod("changeType");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .entityId(zone, "zone")
                .notNull(type, "type"))
                .throwWhenInvalid();
        ZoneInfo retyped = owned(methodObserver, owner, zone).withType(type);
        methodObserver.state(s -> s
                .namedEntity(retyped, "retyped"))
                .throwWhenInvalid();
        repository.update(retyped);
    }

    @Override
    public void share(NaturalistName owner, ZoneId zone, ZoneSharing sharing) {
        MethodObserver methodObserver = observer.forMethod("share");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .entityId(zone, "zone")
                .notNull(sharing, "sharing"))
                .throwWhenInvalid();
        ZoneInfo shared = owned(methodObserver, owner, zone).withSharing(sharing);
        methodObserver.state(s -> s
                .namedEntity(shared, "shared"))
                .throwWhenInvalid();
        // the gallery's photos, from one read: input-bounded by the one zone. A stored row that is not valid is
        // counted and left out: sharing only carries the gallery along, so it still goes through
        Set<PhotoId> photos = gallery.getByZone(zone).stream()
                .filter(methodObserver.validState(Level.WARN, (s, photo) -> s.observable(photo, "photo")))
                .map(ZonePhoto::photo)
                .collect(Collectors.toSet());
        if (sharing == ZoneSharing.PRIVATE) {
            // photos first: a failure here leaves the zone shared, never a private zone with public photos
            try {
                photoStore.setVisibility(photos, Visibility.PRIVATE);
            } catch (RuntimeException e) {
                methodObserver.noticeError("photosHide", e, Handling.RETHROWN);
                throw e;
            }
            repository.update(shared);
            return;
        }
        repository.update(shared);
        try {
            photoStore.setVisibility(photos, Visibility.PUBLIC);
        } catch (RuntimeException e) {
            // the zone is shared, its photos are still private: visitors see the zone without its tiles, and sharing
            // it again publishes them
            methodObserver.noticeError("photosShow", e, Handling.SWALLOWED);
        }
    }

    /** The zone, once it is known to exist and to be the owner's: one refusal for a stranger's zone and a missing one. */
    private ZoneInfo owned(MethodObserver methodObserver, NaturalistName owner, ZoneId zone) {
        Optional<ZoneInfo> found = repository.getByName(zone);
        methodObserver.state(s -> s
                .isPresent(found, "zoneFound")
                .when(found.isPresent(), c -> c
                        .isTrue(owner.equals(found.get().owner()), "ownedByCaller")))
                .throwWhenInvalid(NotZoneOwnerException::new);
        return found.get();
    }

    /** Refuses a name the owner already gives to a zone other than {@code except}. */
    private void requireNameFree(MethodObserver methodObserver, NaturalistName owner, ZoneName name,
                                 ZoneId except) {
        ZoneInfo existingZone = repository.findByOwnerAndName(owner, name);
        methodObserver
                .state(s -> s.isTrue(existingZone == null || existingZone.id().equals(except), "zoneExists"))
                .throwWhenInvalid(ZoneNameTakenException::new);
    }

    /** A write that loses a race on the name is the same refusal as the pre-check's. */
    private void write(MethodObserver methodObserver, Runnable write) {
        try {
            write.run();
        } catch (UniqueConstraintException e) {
            methodObserver.refused("nameFreeForOwner")
                    .throwWhenInvalid(ZoneNameTakenException::new);
        }
    }
}
