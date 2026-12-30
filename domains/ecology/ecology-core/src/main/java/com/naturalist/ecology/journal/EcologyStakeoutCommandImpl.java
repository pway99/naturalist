package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Records, corrects and deletes a naturalist's own stakeouts, each as a unit through a {@code Transaction<Stakeout>}:
 * the info and its finds commit or roll back together. A delete takes the finds and the story links with the info.
 */
@DomainService
class EcologyStakeoutCommandImpl implements JournalCommand.StakeoutCommand {

    private static final Observer observer = Observer.forClass(EcologyStakeoutCommandImpl.class);
    private final JournalRepository.StakeoutInfoRepository infos;
    private final EcologyStakeoutFactory factory;
    private final EcologyRecordStakeoutTransaction recordTransaction;
    private final EcologyReviseStakeoutTransaction reviseTransaction;
    private final EcologyDeleteStakeoutTransaction deleteTransaction;
    private final EcologyParticipants participants;
    private final EcologyZones zones;

    EcologyStakeoutCommandImpl(JournalRepository.StakeoutInfoRepository infos, EcologyStakeoutFactory factory,
                               EcologyRecordStakeoutTransaction recordTransaction,
                               EcologyReviseStakeoutTransaction reviseTransaction,
                               EcologyDeleteStakeoutTransaction deleteTransaction,
                               EcologyParticipants participants, EcologyZones zones) {
        this.infos = infos;
        this.factory = factory;
        this.recordTransaction = recordTransaction;
        this.reviseTransaction = reviseTransaction;
        this.deleteTransaction = deleteTransaction;
        this.participants = participants;
        this.zones = zones;
    }

    @Override
    public StakeoutId record(NaturalistName naturalist, Stakeout stakeout) {
        MethodObserver methodObserver = observer.forMethod("record");
        methodObserver.arguments(i -> i
                .identifier(naturalist, "naturalist")
                .aggregate(stakeout, "stakeout"))
                .throwWhenInvalid();
        methodObserver.arguments(i -> i
                .isTrue(naturalist.equals(stakeout.observedBy()), "recordedByObserver"))
                .throwWhenInvalid();
        Stakeout recorded = stakeout.withInfo(stakeout.info()
                .withNotes(StringUtils.defaultIfBlank(stakeout.notes(), null)));
        methodObserver.state(s -> s
                .aggregate(recorded, "recorded"))
                .throwWhenInvalid();
        requireKnown(methodObserver, naturalist, recorded, null);
        recordTransaction.execute(recorded);
        return recorded.id();
    }

    @Override
    public void correct(NaturalistName viewer, Stakeout corrected) {
        MethodObserver methodObserver = observer.forMethod("correct");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .aggregate(corrected, "corrected"))
                .throwWhenInvalid();
        Optional<StakeoutInfo> found = infos.getByName(corrected.id());
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().observedBy()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        StakeoutInfo stored = found.get();
        store(methodObserver, stored, corrected);
    }

    @Override
    public void correct(NaturalistName viewer, StakeoutId id, UnaryOperator<Stakeout> change) {
        MethodObserver methodObserver = observer.forMethod("correct");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id")
                .notNull(change, "change"))
                .throwWhenInvalid();
        Optional<StakeoutInfo> found = infos.getByName(id);
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().observedBy()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        StakeoutInfo stored = found.get();
        Stakeout corrected = change.apply(factory.assemble(List.of(stored)).get(0));
        methodObserver.state(s -> s.aggregate(corrected, "corrected")).throwWhenInvalid();
        store(methodObserver, stored, corrected);
    }

    private void store(MethodObserver methodObserver, StakeoutInfo stored, Stakeout corrected) {
        // the entry keeps its id: a change that moves it is refused with the same answer as a stranger's id
        // and so does the owner, which is not the corrected entry's to change
        methodObserver
                .state(s -> s
                        .isTrue(stored.id().equals(corrected.id()), "idUnchanged")
                        .isTrue(stored.observedBy().equals(corrected.observedBy()), "ownerUnchanged"))
                .throwWhenInvalid(EntryNotFoundException::new);
        // an organism's stakeout stays one, and a zone's likewise
        methodObserver
                .state(s -> s
                        .notNull(stored.target(), "storedTargetGiven")
                        .when(stored.target() != null, c -> c
                                .isTrue(stored.target().getClass() == corrected.target().getClass(),
                                        "targetKindUnchanged")))
                .throwWhenInvalid();
        requireKnown(methodObserver, stored.observedBy(), corrected, stored.zone());
        reviseTransaction.execute(corrected);
    }

    @Override
    public void delete(NaturalistName viewer, StakeoutId id) {
        MethodObserver methodObserver = observer.forMethod("delete");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id"))
                .throwWhenInvalid();
        Optional<StakeoutInfo> found = infos.getByName(id);
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().observedBy()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        // only what a delete needs is checked, so a stored stakeout that breaks a rule of the whole can still go
        StakeoutRemoval removal = new StakeoutRemoval(found.get());
        methodObserver.state(s -> s
                .aggregate(removal, "removal"))
                .throwWhenInvalid();
        deleteTransaction.execute(removal);
    }

    private void requireKnown(MethodObserver methodObserver, NaturalistName viewer, Stakeout stakeout,
                              @Nullable ZoneId keptZone) {
        // a zone names no organism, and a find in words only names none either
        Set<EntityRef> subjects = Stream.concat(
                Stream.of(stakeout.target().organism()),
                stakeout.finds().stream().map(StakeoutFind::subject))
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<EntityRef> unknown = participants.unknown(subjects);
        methodObserver
                .state(s -> s.isTrue(unknown.isEmpty(), "participantsCatalogued"))
                .throwWhenInvalid(UnknownParticipantException::new);
        EcologyZones.Place place = zones.place(viewer, stakeout.zone(), stakeout.subZone(), keptZone);
        methodObserver
                .state(s -> s
                        .when(stakeout.zone() != null, c -> c.isTrue(place.zoneKnown(), "zoneExists"))
                        .when(stakeout.subZone() != null, c -> c.isTrue(place.subZoneInZone(), "subZoneInZone")))
                .throwWhenInvalid(UnknownZoneException::new);
    }
}
