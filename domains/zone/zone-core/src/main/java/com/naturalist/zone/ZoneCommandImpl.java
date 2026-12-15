package com.naturalist.zone;

import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Adds a zone and lets its owner rename, retype and share it. The title check is one read of what the owner can see,
 * narrowed to their own zones; the repository's unique constraint stays the backstop for a race.
 */
@DomainService
class ZoneCommandImpl implements ZoneCommand {

    private static final Observer observer = Observer.forClass(ZoneCommandImpl.class);
    private final ZoneRepository.InfoRepository infos;

    ZoneCommandImpl(ZoneRepository.InfoRepository infos) {
        this.infos = Objects.requireNonNull(infos, "infos");
    }

    @Override
    public ZoneId add(NaturalistName owner, ZoneName title, ZoneType type) {
        MethodObserver methodObserver = observer.forMethod("add");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .namedValue(title, "title")
                .notNull(type, "type"))
                .throwWhenInvalid();
        requireTitleFree(methodObserver, owner, title, null);
        ZoneInfo added = new ZoneInfo(ZoneId.create(), title, type, owner, ZoneSharing.PRIVATE);
        methodObserver.state(s -> s
                .namedEntity(added, "added"))
                .throwWhenInvalid();
        write(methodObserver, () -> infos.insert(added));
        return added.id();
    }

    @Override
    public void rename(NaturalistName owner, ZoneId zone, ZoneName title) {
        MethodObserver methodObserver = observer.forMethod("rename");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .entityId(zone, "zone")
                .namedValue(title, "title"))
                .throwWhenInvalid();
        ZoneInfo stored = owned(methodObserver, owner, zone);
        if (stored.name().equals(title)) {
            return;
        }
        requireTitleFree(methodObserver, owner, title, zone);
        write(methodObserver, () -> infos.update(stored.withName(title)));
    }

    @Override
    public void changeType(NaturalistName owner, ZoneId zone, ZoneType type) {
        MethodObserver methodObserver = observer.forMethod("changeType");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .entityId(zone, "zone")
                .notNull(type, "type"))
                .throwWhenInvalid();
        infos.update(owned(methodObserver, owner, zone).withType(type));
    }

    @Override
    public void share(NaturalistName owner, ZoneId zone, ZoneSharing sharing) {
        MethodObserver methodObserver = observer.forMethod("share");
        methodObserver.arguments(i -> i
                .entityName(owner, "owner")
                .entityId(zone, "zone")
                .notNull(sharing, "sharing"))
                .throwWhenInvalid();
        infos.update(owned(methodObserver, owner, zone).withSharing(sharing));
    }

    /** The zone, once it is known to exist and to be the owner's: one refusal for a stranger's zone and a missing one. */
    private ZoneInfo owned(MethodObserver methodObserver, NaturalistName owner, ZoneId zone) {
        Optional<ZoneInfo> found = infos.getByName(zone);
        methodObserver
                .state(s -> s.isPresent(found, "zoneFound"))
                .throwWhenInvalid(NotZoneOwnerException::new);
        ZoneInfo stored = found.get();
        methodObserver
                .state(s -> s.isTrue(owner.equals(stored.owner()), "ownedByCaller"))
                .throwWhenInvalid(NotZoneOwnerException::new);
        return stored;
    }

    /** Refuses a title the owner already gives to a zone other than {@code except}. */
    private void requireTitleFree(MethodObserver methodObserver, NaturalistName owner, ZoneName title,
                                  ZoneId except) {
        List<ZoneInfo> visible = infos.getVisibleTo(owner);
        boolean taken = visible.stream()
                .filter(each -> owner.equals(each.owner()))
                .filter(each -> !each.id().equals(except))
                .anyMatch(each -> each.name().equals(title));
        methodObserver
                .state(s -> s.isFalse(taken, "titleFreeForOwner"))
                .throwWhenInvalid(ZoneTitleTakenException::new);
    }

    /** A write that loses a race on the title is the same refusal as the pre-check's. */
    private void write(MethodObserver methodObserver, Runnable write) {
        try {
            write.run();
        } catch (UniqueConstraintException e) {
            methodObserver.noticeError("zoneTitleRace", e, Handling.WRAPPED);
            methodObserver.refused("titleFreeForOwner")
                    .throwWhenInvalid(ZoneTitleTakenException::new);
            throw e;
        }
    }
}
