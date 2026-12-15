package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.SightingId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Records, corrects and deletes a naturalist's own sightings. Every refusal is counted and thrown before
 * anything is written; a delete takes the stored photo files only after the database work has committed.
 */
@DomainService
class EcologySightingCommandImpl implements JournalCommand.SightingCommand {

    private static final Observer observer = Observer.forClass(EcologySightingCommandImpl.class);
    private final JournalRepository.SightingRepository sightings;
    private final JournalRepository.SightingPhotoRepository photos;
    private final EcologyCorrectSightingTransaction correctTransaction;
    private final EcologyDeleteSightingTransaction deleteTransaction;
    private final EcologyParticipants participants;
    private final EcologyZones zones;
    private final ImageStore imageStore;

    EcologySightingCommandImpl(JournalRepository.SightingRepository sightings,
                               JournalRepository.SightingPhotoRepository photos,
                               EcologyCorrectSightingTransaction correctTransaction,
                               EcologyDeleteSightingTransaction deleteTransaction,
                               EcologyParticipants participants, EcologyZones zones, ImageStore imageStore) {
        this.sightings = Objects.requireNonNull(sightings, "sightings");
        this.photos = Objects.requireNonNull(photos, "photos");
        this.correctTransaction = Objects.requireNonNull(correctTransaction, "correctTransaction");
        this.deleteTransaction = Objects.requireNonNull(deleteTransaction, "deleteTransaction");
        this.participants = Objects.requireNonNull(participants, "participants");
        this.zones = Objects.requireNonNull(zones, "zones");
        this.imageStore = Objects.requireNonNull(imageStore, "imageStore");
    }

    @Override
    public SightingId record(NaturalistName naturalist, List<Participant> participants,
                             List<Interaction> interactions, Instant observedOn, @Nullable ZoneId zone,
                             @Nullable SubZoneName subZone, @Nullable String notes) {
        MethodObserver methodObserver = observer.forMethod("record");
        methodObserver.arguments(i -> i
                .identifier(naturalist, "naturalist")
                .notEmpty(participants, "participants")
                .noNullElements(participants, "participants")
                .noNullElements(interactions, "interactions")
                .notNull(observedOn, "observedOn")
                .entityIdOrNull(zone, "zone")
                .entityNameOrNull(subZone, "subZone")
                .maxLength(notes, Sighting.MAX_NOTES_LENGTH, "notes"))
                .throwWhenInvalid();
        Sighting sighting = new Sighting(SightingId.create(), naturalist, participants, interactions, observedOn,
                zone, subZone, null, StringUtils.defaultIfBlank(notes, null), null);
        methodObserver.state(s -> s.namedEntity(sighting, "sighting")).throwWhenInvalid();
        requireKnown(methodObserver, naturalist, sighting, null);
        sightings.insert(sighting);
        return sighting.id();
    }

    @Override
    public void correct(NaturalistName viewer, Sighting corrected) {
        MethodObserver methodObserver = observer.forMethod("correct");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .namedEntity(corrected, "corrected"))
                .throwWhenInvalid();
        Sighting stored = EcologyEntries.ownedBy(methodObserver, sightings.getByName(corrected.id()),
                Sighting::observedBy, viewer);
        store(methodObserver, stored, corrected);
    }

    @Override
    public void correct(NaturalistName viewer, SightingId id, UnaryOperator<Sighting> change) {
        MethodObserver methodObserver = observer.forMethod("correct");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id")
                .notNull(change, "change"))
                .throwWhenInvalid();
        Sighting stored = EcologyEntries.ownedBy(methodObserver, sightings.getByName(id), Sighting::observedBy, viewer);
        Sighting corrected = change.apply(stored);
        methodObserver.state(s -> s.namedEntity(corrected, "corrected")).throwWhenInvalid();
        store(methodObserver, stored, corrected);
    }

    private void store(MethodObserver methodObserver, Sighting stored, Sighting corrected) {
        // the entry keeps its id: a change that moves it is refused with the same answer as a stranger's id
        // and so does the owner, which is not the corrected entry's to change
        methodObserver
                .state(s -> s
                        .isTrue(stored.id().equals(corrected.id()), "idUnchanged")
                        .isTrue(stored.observedBy().equals(corrected.observedBy()), "ownerUnchanged"))
                .throwWhenInvalid(EntryNotFoundException::new);
        requireKnown(methodObserver, stored.observedBy(), corrected, stored.zone());
        // a photo stops showing a participant the correction takes away; one that showed nothing stays untagged.
        // A stored photo that fails its own rules is left as it is and counted: it does not stop the correction.
        Set<EntityRef> kept = EcologyEntries.participantSubjects(corrected);
        List<SightingPhoto> retagged = photos.getBySightings(Set.of(corrected.id())).stream()
                .filter(methodObserver.validState(Level.WARN, (s, photo) -> s.namedEntity(photo, "photo")))
                .filter(photo -> !kept.containsAll(photo.shows()))
                .map(photo -> photo.withShows(photo.shows().stream().filter(kept::contains).toList()))
                .toList();
        SightingCorrection correction = new SightingCorrection(corrected, retagged);
        methodObserver.state(s -> s.aggregate(correction, "correction")).throwWhenInvalid();
        correctTransaction.execute(correction);
    }

    @Override
    public void delete(NaturalistName viewer, SightingId id) {
        MethodObserver methodObserver = observer.forMethod("delete");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id"))
                .throwWhenInvalid();
        Sighting sighting = EcologyEntries.ownedBy(methodObserver, sightings.getByName(id),
                Sighting::observedBy, viewer);
        List<SightingPhoto> attached = photos.getBySightings(Set.of(id));
        SightingRemoval removal = new SightingRemoval(sighting, attached);
        methodObserver.state(s -> s.aggregate(removal, "removal")).throwWhenInvalid();
        deleteTransaction.execute(removal);
        // The rows are gone and committed: the files are best-effort now. A failed delete leaves a file on disk,
        // so it is counted, and the rest are still tried.
        for (SightingPhoto photo : attached) {
            try {
                imageStore.delete(JournalSettings.IMAGE_SPACE, photo.resourceName());
            } catch (RuntimeException deleteFailure) {
                methodObserver.noticeError("fileDelete", deleteFailure, Handling.SWALLOWED);
            }
        }
    }

    private void requireKnown(MethodObserver methodObserver, NaturalistName viewer, Sighting sighting,
                              @Nullable ZoneId keptZone) {
        Set<EntityRef> unknown = participants.unknown(EcologyEntries.participantSubjects(sighting));
        methodObserver
                .state(s -> s.isTrue(unknown.isEmpty(), "participantsCatalogued"))
                .throwWhenInvalid(UnknownParticipantException::new);
        zones.require(methodObserver, viewer, sighting.zone(), sighting.subZone(), keptZone);
    }
}
