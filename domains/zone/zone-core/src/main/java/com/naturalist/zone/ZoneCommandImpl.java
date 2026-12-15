package com.naturalist.zone;

import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Objects;

/**
 * Adds a zone and lets its owner rename, retype and share it. The name check is one read of what the owner can see,
 * narrowed to their own zones; the repository's unique constraint stays the backstop for a race.
 */
@DomainService
class ZoneCommandImpl implements ZoneCommand {

    private static final Observer observer = Observer.forClass(ZoneCommandImpl.class);
    private final ZoneRepository.InfoRepository repository;
    private final PhotoCommand photoCommand;

    ZoneCommandImpl(ZoneRepository.InfoRepository repository, PhotoCommand photoCommand) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.photoCommand = Objects.requireNonNull(photoCommand, "photoCommand");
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
        write(methodObserver, () -> repository.update(stored.withName(name)));
    }

    @Override
    public void changeType(NaturalistName owner, ZoneId zone, ZoneType type) {
        MethodObserver methodObserver = observer.forMethod("changeType");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .entityId(zone, "zone")
                .notNull(type, "type"))
                .throwWhenInvalid();
        repository.update(owned(methodObserver, owner, zone).withType(type));
    }

    @Override
    public void share(NaturalistName owner, ZoneId zone, ZoneSharing sharing) {
        MethodObserver methodObserver = observer.forMethod("share");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .entityId(zone, "zone")
                .notNull(sharing, "sharing"))
                .throwWhenInvalid();
        repository.update(owned(methodObserver, owner, zone).withSharing(sharing));
    }

    /** The zone, once it is known to exist and to be the owner's: one refusal for a stranger's zone and a missing one. */
    private ZoneInfo owned(MethodObserver methodObserver, NaturalistName owner, ZoneId zone) {
        return ZoneOwnership.owned(methodObserver, repository.getByName(zone), owner);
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
            methodObserver.noticeError("zoneNameRace", e, Handling.WRAPPED);
            methodObserver.refused("nameFreeForOwner")
                    .throwWhenInvalid(ZoneNameTakenException::new);
            throw e;
        }
    }
}
