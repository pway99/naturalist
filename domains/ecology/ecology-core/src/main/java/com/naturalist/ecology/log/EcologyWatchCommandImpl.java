package com.naturalist.ecology.log;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.WatchId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Records, corrects and deletes a naturalist's own timed watches. Stories that link a deleted watch lose the
 * link in the repository, so a delete touches no story here.
 */
@DomainService
class EcologyWatchCommandImpl implements LogCommand.WatchCommand {

    private static final Observer observer = Observer.forClass(EcologyWatchCommandImpl.class);
    private final LogRepository.WatchRepository watches;
    private final EcologyParticipants participants;
    private final EcologyZones zones;

    EcologyWatchCommandImpl(LogRepository.WatchRepository watches, EcologyParticipants participants,
                            EcologyZones zones) {
        this.watches = Objects.requireNonNull(watches, "watches");
        this.participants = Objects.requireNonNull(participants, "participants");
        this.zones = Objects.requireNonNull(zones, "zones");
    }

    @Override
    public WatchId record(NaturalistName naturalist, Participant target, Instant startedOn, Duration duration,
                          List<Watch.Found> found, @Nullable ZoneName zone, @Nullable SubZoneName subZone,
                          @Nullable String notes) {
        MethodObserver methodObserver = observer.forMethod("record");
        methodObserver.arguments(i -> i
                .identifier(naturalist, "naturalist")
                .valueObject(target, "target")
                .notNull(startedOn, "startedOn")
                .notNull(duration, "duration")
                .noNullElements(found, "found")
                .entityNameOrNull(zone, "zone")
                .entityNameOrNull(subZone, "subZone")
                .maxLength(notes, Watch.MAX_NOTES_LENGTH, "notes"))
                .throwWhenInvalid();
        Watch watch = new Watch(WatchId.create(), naturalist, target, startedOn, duration, found, zone, subZone,
                null, StringUtils.defaultIfBlank(notes, null));
        methodObserver.state(s -> s.namedEntity(watch, "watch")).throwWhenInvalid();
        requireKnown(methodObserver, watch);
        watches.insert(watch);
        return watch.id();
    }

    @Override
    public void correct(NaturalistName viewer, Watch corrected) {
        MethodObserver methodObserver = observer.forMethod("correct");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .namedEntity(corrected, "corrected"))
                .throwWhenInvalid();
        Watch stored = EcologyEntries.ownedBy(methodObserver, watches.getByName(corrected.id()),
                Watch::observedBy, viewer);
        store(methodObserver, stored, corrected);
    }

    @Override
    public void correct(NaturalistName viewer, WatchId id, UnaryOperator<Watch> change) {
        MethodObserver methodObserver = observer.forMethod("correct");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id")
                .notNull(change, "change"))
                .throwWhenInvalid();
        Watch stored = EcologyEntries.ownedBy(methodObserver, watches.getByName(id), Watch::observedBy, viewer);
        Watch corrected = change.apply(stored);
        methodObserver.state(s -> s.namedEntity(corrected, "corrected")).throwWhenInvalid();
        store(methodObserver, stored, corrected);
    }

    private void store(MethodObserver methodObserver, Watch stored, Watch corrected) {
        // the entry keeps its id: a change that moves it is refused with the same answer as a stranger's id
        // and so does the owner, which is not the corrected entry's to change
        methodObserver
                .state(s -> s
                        .isTrue(stored.id().equals(corrected.id()), "idUnchanged")
                        .isTrue(stored.observedBy().equals(corrected.observedBy()), "ownerUnchanged"))
                .throwWhenInvalid(EntryNotFoundException::new);
        requireKnown(methodObserver, corrected);
        watches.update(corrected);
    }

    @Override
    public void delete(NaturalistName viewer, WatchId id) {
        MethodObserver methodObserver = observer.forMethod("delete");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id"))
                .throwWhenInvalid();
        EcologyEntries.ownedBy(methodObserver, watches.getByName(id), Watch::observedBy, viewer);
        watches.delete(id);
    }

    private void requireKnown(MethodObserver methodObserver, Watch watch) {
        Set<EntityRef> subjects = new LinkedHashSet<>();
        subjects.add(watch.target().subject());
        watch.found().forEach(each -> subjects.add(each.subject()));
        Set<EntityRef> unknown = participants.unknown(subjects);
        methodObserver
                .state(s -> s.isTrue(unknown.isEmpty(), "participantsCatalogued"))
                .throwWhenInvalid(UnknownParticipantException::new);
        zones.require(methodObserver, watch.zone(), watch.subZone());
    }
}
