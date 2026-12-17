package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.SightingId;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationOutcome;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.photos.PhotoCommand;
import com.naturalist.photos.PhotoId;
import com.naturalist.resilience.BulkheadFullException;
import com.naturalist.vision.ImageMetadata;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Records, corrects and deletes a naturalist's own sightings. Every refusal is counted and thrown before
 * anything is written; a delete releases the stored photos only after the database work has committed. A sighting
 * with a participant identified from a photo is checked whole before the one identification it may spend.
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
    private final PhotoCommand photoStore;
    private final IdentificationCommand identificationCommand;
    private final EcologyPhotoCommandImpl photoCommand;
    private final EcologySharedPhotoReceivers receivers;

    EcologySightingCommandImpl(JournalRepository.SightingRepository sightings,
                               JournalRepository.SightingPhotoRepository photos,
                               EcologyCorrectSightingTransaction correctTransaction,
                               EcologyDeleteSightingTransaction deleteTransaction,
                               EcologyParticipants participants, EcologyZones zones, PhotoCommand photoStore,
                               IdentificationCommand identificationCommand, EcologyPhotoCommandImpl photoCommand,
                               EcologySharedPhotoReceivers receivers) {
        this.sightings = Objects.requireNonNull(sightings, "sightings");
        this.photos = Objects.requireNonNull(photos, "photos");
        this.correctTransaction = Objects.requireNonNull(correctTransaction, "correctTransaction");
        this.deleteTransaction = Objects.requireNonNull(deleteTransaction, "deleteTransaction");
        this.participants = Objects.requireNonNull(participants, "participants");
        this.zones = Objects.requireNonNull(zones, "zones");
        this.photoStore = Objects.requireNonNull(photoStore, "photoStore");
        this.identificationCommand = Objects.requireNonNull(identificationCommand, "identificationCommand");
        this.photoCommand = Objects.requireNonNull(photoCommand, "photoCommand");
        this.receivers = Objects.requireNonNull(receivers, "receivers");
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
        requireRecordable(methodObserver, sighting, s -> s.namedEntity(sighting, "sighting"));
        sightings.insert(sighting);
        return sighting.id();
    }

    @Override
    public IdentifiedSighting recordIdentified(NaturalistName naturalist, List<Participant> searched,
                                               List<Interaction> interactions, Instant observedOn,
                                               @Nullable ZoneId zone, @Nullable SubZoneName subZone,
                                               @Nullable GridCell area, @Nullable String notes, IdentifyRow row) {
        MethodObserver methodObserver = observer.forMethod("recordIdentified");
        methodObserver.arguments(i -> i
                .identifier(naturalist, "naturalist")
                .valueObjectCollection(searched, "searched")
                .valueObjectCollection(interactions, "interactions")
                .notNull(observedOn, "observedOn")
                .entityIdOrNull(zone, "zone")
                .entityNameOrNull(subZone, "subZone")
                .valueObjectOrNull(area, "area")
                .maxLength(notes, Sighting.MAX_NOTES_LENGTH, "notes")
                .valueObject(row, "row"))
                .throwWhenInvalid();
        // the interactions name only searched participants: the identified one has no name until the model answers
        Sighting awaiting = new Sighting(SightingId.create(), naturalist, searched, interactions, observedOn, zone,
                subZone, area, StringUtils.defaultIfBlank(notes, null), null);
        requireRecordable(methodObserver, awaiting, awaiting.invariantsAwaitingIdentified());
        return switch (identify(methodObserver, naturalist, observedOn, row)) {
            case Identified.NotKept notKept -> notKept.answer();
            case Identified.Kept kept -> {
                Sighting sighting = withIdentified(awaiting, kept, row);
                methodObserver.state(s -> s.namedEntity(sighting, "sighting")).throwWhenInvalid();
                sightings.insert(sighting);
                addPhoto(methodObserver, sighting, row, kept.received().landing());
                yield recorded(sighting, kept);
            }
        };
    }

    @Override
    public IdentifiedSighting correctIdentified(NaturalistName viewer, SightingId id, UnaryOperator<Sighting> change,
                                                IdentifyRow row) {
        MethodObserver methodObserver = observer.forMethod("correctIdentified");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id")
                .notNull(change, "change")
                .valueObject(row, "row"))
                .throwWhenInvalid();
        Sighting stored = EcologyEntries.ownedBy(methodObserver, sightings.getByName(id), Sighting::observedBy, viewer);
        // the change sees the stored sighting first, so a caller that shows its form again needs no second read
        Sighting awaiting = change.apply(stored);
        // one identification per sighting: a sighting that has one is refused before another is spent
        methodObserver.state(s -> s
                .isTrue(stored.identification() == null, "notYetIdentified"))
                .throwWhenInvalid(AlreadyIdentifiedException::new);
        methodObserver.state(s -> s.notNull(awaiting, "corrected")).throwWhenInvalid();
        methodObserver.state(awaiting.invariantsAwaitingIdentified()).throwWhenInvalid();
        List<SightingPhoto> attached = requireCorrectable(methodObserver, stored, awaiting);
        return switch (identify(methodObserver, viewer, awaiting.observedOn(), row)) {
            case Identified.NotKept notKept -> notKept.answer();
            case Identified.Kept kept -> {
                Sighting corrected = withIdentified(awaiting, kept, row);
                methodObserver.state(s -> s.namedEntity(corrected, "corrected")).throwWhenInvalid();
                commitCorrection(methodObserver, corrected, attached);
                addPhoto(methodObserver, corrected, row, kept.received().landing());
                yield recorded(corrected, kept);
            }
        };
    }

    /** What one identification of the row's photo came to, as this command reads it. */
    private sealed interface Identified {
        record Kept(IdentificationOutcome.Received received) implements Identified {
        }

        record NotKept(IdentifiedSighting.NotKept answer) implements Identified {
        }
    }

    /**
     * The one identification a save may spend, keeping only the name: its own refusals propagate as thrown, and a
     * reply that is not kept is an outcome, counted at INFO. The row's location and area, and when the sighting was
     * observed, are context for the model only: the identification writes none of them.
     */
    private Identified identify(MethodObserver methodObserver, NaturalistName naturalist, Instant observedOn,
                                IdentifyRow row) {
        IdentificationOutcome outcome = identificationCommand.identify(row.photo(),
                new ImageMetadata(row.location(), observedOn), naturalist, row.target().strip(), null, row.area());
        methodObserver.state(s -> s.valueObject(outcome, "outcome")).throwWhenInvalid();
        return switch (outcome) {
            case IdentificationOutcome.Received received -> new Identified.Kept(received);
            case IdentificationOutcome.NotKept notKept -> {
                methodObserver.refused("identificationKept").observe(Level.INFO);
                ProposedAnswer answer = notKept.answer();
                yield new Identified.NotKept(new IdentifiedSighting.NotKept(notKept.reason().name(),
                        answer == null ? null : deepestName(answer), answer == null ? null : answer.commonName(),
                        notKept.modelNote(), notKept.addressSeen(), answer == null ? null : answer.evidence(),
                        eolLineage(methodObserver, notKept)));
            }
        };
    }

    /**
     * EOL's lineage for the answer it placed, root first, or null when EOL placed nothing (its placement is null when
     * EOL could not be asked, and an unplaced one has no lineage). A placed taxon without a lineage or its steps is
     * counted and handed on as not placed.
     */
    private static @Nullable List<String> eolLineage(MethodObserver methodObserver,
                                                     IdentificationOutcome.NotKept notKept) {
        if (notKept.placement() == null || !notKept.placement().isPlaced()) {
            return null;
        }
        if (methodObserver.state(s -> s
                .notNull(notKept.placement().lineage(), "placementLineage")
                .whenNotNull(notKept.placement().lineage(), c -> c
                        .notNull(notKept.placement().lineage().steps(), "placementSteps")))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return notKept.placement().lineage().steps().stream()
                .map(step -> step.canonicalName())
                .toList();
    }

    /** The deepest name the model proposed, or null when it proposed none. */
    private static @Nullable String deepestName(ProposedAnswer answer) {
        return answer.lineage().deepestFirst().stream().findFirst().map(Map.Entry::getValue).orElse(null);
    }

    /**
     * {@code awaiting} with the identified participant and the model's identification. The identified participant
     * takes the row's count and stage; when a searched participant already names the same entry the two are one,
     * the searched one's count and stage winning where set.
     */
    private static Sighting withIdentified(Sighting awaiting, Identified.Kept kept, IdentifyRow row) {
        EntityRef landing = kept.received().landing();
        List<Participant> merged = new ArrayList<>();
        boolean found = false;
        for (Participant participant : awaiting.participants()) {
            if (participant.subject().equals(landing)) {
                found = true;
                merged.add(new Participant(landing,
                        participant.count() != null ? participant.count() : row.count(),
                        participant.stage() != null ? participant.stage() : row.stage()));
            } else {
                merged.add(participant);
            }
        }
        if (!found) {
            merged.add(new Participant(landing, row.count(), row.stage()));
        }
        return awaiting.withParticipants(List.copyOf(merged))
                .withIdentification(kept.received().identification());
    }

    /**
     * Adds the row's photo to the saved sighting, showing the identified participant. The sighting is already written
     * and the identification spent, and a save never spends a second one, so any failure to keep the photo is counted
     * and the photo left out: the sighting stays and the caller still learns it was recorded.
     */
    private void addPhoto(MethodObserver methodObserver, Sighting sighting, IdentifyRow row, EntityRef landing) {
        try {
            photoCommand.storeShowing(methodObserver, sighting, row.photo(), List.of(landing));
        } catch (BulkheadFullException busy) {
            methodObserver.refused("notBusy").observe(Level.WARN);
        } catch (RuntimeException notKept) {
            // the store refused it or failed, or its row failed: the stored photo is already released
            methodObserver.noticeError("photoStore", notKept, Handling.SWALLOWED);
        }
    }

    private static IdentifiedSighting recorded(Sighting sighting, Identified.Kept kept) {
        return new IdentifiedSighting.Recorded(sighting.id(), kept.received().landing(),
                kept.received().routingNote(), kept.received().checkedAgainstEol());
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
        List<SightingPhoto> attached = requireCorrectable(methodObserver, stored, corrected);
        commitCorrection(methodObserver, corrected, attached);
    }

    /**
     * Every check a correction runs before anything is written or spent. Returns the sighting's well-formed photos,
     * read once here for the share check and handed to {@link #commitCorrection}.
     */
    private List<SightingPhoto> requireCorrectable(MethodObserver methodObserver, Sighting stored,
                                                   Sighting corrected) {
        // the entry keeps its id: a change that moves it is refused with the same answer as a stranger's id
        // and so does the owner, which is not the corrected entry's to change
        methodObserver
                .state(s -> s
                        .isTrue(stored.id().equals(corrected.id()), "idUnchanged")
                        .isTrue(stored.observedBy().equals(corrected.observedBy()), "ownerUnchanged"))
                .throwWhenInvalid(EntryNotFoundException::new);
        // only what the correction adds is asked of the catalogue: a participant already stored stays, even one the
        // catalogue does not know yet (an identified rank written after the catalogue was built)
        Set<EntityRef> added = new LinkedHashSet<>(EcologyEntries.participantSubjects(corrected));
        // a stored participant that fails its own rules is left out of the comparison and counted: it does not stop
        // the correction, and at worst its subject is asked of the catalogue again
        if (!methodObserver.state(s -> s.notNull(stored.participants(), "storedParticipants"))
                .observe(Level.WARN)
                .isNotValid()) {
            stored.participants().stream()
                    .filter(methodObserver.validState(Level.WARN, (s, p) -> s.valueObject(p, "storedParticipant")))
                    .forEach(storedParticipant -> added.remove(storedParticipant.subject()));
        }
        requireKnown(methodObserver, stored.observedBy(), corrected, added, stored.zone());
        // A stored photo that fails its own rules is left as it is and counted: it does not stop the correction.
        List<SightingPhoto> attached = photos.getBySightings(Set.of(corrected.id())).stream()
                .filter(methodObserver.validState(Level.WARN, (s, photo) -> s.namedEntity(photo, "photo")))
                .toList();
        // the organism a photo is submitted or shared for stays a participant
        List<EntityRef> kept = List.copyOf(EcologyEntries.participantSubjects(corrected));
        methodObserver
                .state(s -> s.isTrue(attached.stream().allMatch(photo -> photo.keepsShareSubject(kept)),
                        "shareSubjectKept"))
                .throwWhenInvalid(ShareSubjectRemovedException::new);
        return attached;
    }

    private void commitCorrection(MethodObserver methodObserver, Sighting corrected, List<SightingPhoto> attached) {
        // a photo stops showing a participant the correction takes away, and a returned share for it goes; one that
        // showed nothing stays untagged
        Set<EntityRef> kept = EcologyEntries.participantSubjects(corrected);
        List<SightingPhoto> retagged = attached.stream()
                .filter(photo -> !kept.containsAll(photo.shows()))
                .map(photo -> photo.retag(photo.shows().stream().filter(kept::contains).toList()))
                .toList();
        SightingCorrection correction = new SightingCorrection(corrected, retagged);
        methodObserver.state(s -> s.aggregate(correction, "correction")).throwWhenInvalid();
        correctTransaction.execute(correction);
    }

    @Override
    public void correctIdentification(NaturalistName viewer, SightingId id, EntityRef from, EntityRef to) {
        MethodObserver methodObserver = observer.forMethod("correctIdentification");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id")
                .valueObject(from, "from")
                .valueObject(to, "to"))
                .throwWhenInvalid();
        correctIdentification(methodObserver, viewer, id, from, false, storedSubjects -> {
            // both rules are the correction's own, checked together so a correction that breaks both reports both
            methodObserver.state(s -> s
                    .isTrue(storedSubjects.contains(from), "fromIsParticipant")
                    .isTrue(!from.equals(to), "toDiffers"))
                    .throwWhenInvalid();
            return to;
        });
    }

    @Override
    public void correctIdentification(NaturalistName viewer, SightingId id, EntityRef from, Supplier<EntityRef> to) {
        MethodObserver methodObserver = observer.forMethod("correctIdentification");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id")
                .valueObject(from, "from")
                .notNull(to, "to"))
                .throwWhenInvalid();
        // the organism {@code to} answers was catalogued by it, after the catalogue this command reads was built
        correctIdentification(methodObserver, viewer, id, from, true, storedSubjects -> {
            // nothing is asked of {@code to} for a correction the journal refuses
            methodObserver.state(s -> s
                    .isTrue(storedSubjects.contains(from), "fromIsParticipant"))
                    .throwWhenInvalid();
            EntityRef landed = to.get();
            methodObserver.state(s -> s
                    .valueObject(landed, "landed")
                    .whenNotNull(landed, c -> c.isTrue(!from.equals(landed), "toDiffers")))
                    .throwWhenInvalid();
            return landed;
        });
    }

    /**
     * The correction of {@code from} to the organism {@code target} names from the stored sighting's participants,
     * asked once the sighting is read and found to be the viewer's; {@code target} checks the correction's own rules.
     * An organism {@code catalogued} by {@code target} itself is not asked of the catalogue, which was built before it
     * existed; any other organism new to the sighting is.
     */
    private void correctIdentification(MethodObserver methodObserver, NaturalistName viewer, SightingId id,
                                       EntityRef from, boolean catalogued,
                                       Function<Set<EntityRef>, EntityRef> target) {
        Sighting stored = EcologyEntries.ownedBy(methodObserver, sightings.getByName(id), Sighting::observedBy, viewer);
        methodObserver.state(s -> s
                .namedEntity(stored, "stored"))
                .throwWhenInvalid();
        Set<EntityRef> storedSubjects = EcologyEntries.participantSubjects(stored);
        EntityRef to = target.apply(storedSubjects);
        Sighting corrected = replaced(stored, from, to);
        methodObserver.state(s -> s.namedEntity(corrected, "corrected")).throwWhenInvalid();
        // only an organism new to the sighting is asked of the catalogue; the zone stays as it was
        requireKnown(methodObserver, viewer, corrected,
                catalogued || storedSubjects.contains(to) ? Set.of() : Set.of(to), stored.zone());
        // A stored photo that fails its own rules is left as it is and counted: it does not stop the correction.
        List<SightingPhoto> attached = photos.getBySightings(Set.of(id)).stream()
                .filter(methodObserver.validState(Level.WARN, (s, photo) -> s.namedEntity(photo, "photo")))
                .toList();
        List<SightingPhoto> moved = attached.stream()
                .filter(photo -> photo.shows().contains(from) || sharedFor(photo, from))
                .map(photo -> movedTo(photo, from, to))
                .toList();
        // the moved photos keep showing what their shares are for, each organism once
        SightingCorrection correction = new SightingCorrection(corrected, moved);
        methodObserver.state(s -> s.aggregate(correction, "correction")).throwWhenInvalid();
        List<PhotoId> listed = attached.stream()
                .filter(photo -> sharedFor(photo, from) && photo.share().status() == ShareStatus.SHARED)
                .map(SightingPhoto::photo)
                .toList();
        if (!listed.isEmpty()) {
            moveListings(methodObserver, stored, from, to, listed);
        }
        try {
            correctTransaction.execute(correction);
        } catch (RuntimeException e) {
            methodObserver.noticeError("correctionWrite", e, Handling.RETHROWN);
            if (!listed.isEmpty()) {
                moveListingsBack(methodObserver, stored, from, to, listed);
            }
            throw e;
        }
    }

    /**
     * Best effort, after the journal write failed with the listings already moved: each photo is shared with
     * {@code from}'s domain again and, only once that holds, withdrawn from {@code to}'s, so the pages match the
     * journal, which still says {@code from}. A failure here is noticed as swallowed, and the caller rethrows the
     * journal's own. When the share back fails the photo stays listed on {@code to}, as the correction planned, and the
     * same correction again finishes the move; when only the withdraw fails it is listed on both until then. Either
     * way the photo is never left off every page.
     */
    private void moveListingsBack(MethodObserver methodObserver, Sighting stored, EntityRef from, EntityRef to,
                                  List<PhotoId> listed) {
        SharedPhotoReceiver toReceiver = receivers.forDomain(to.domain());
        SharedPhotoReceiver fromReceiver = receivers.forDomain(from.domain());
        for (PhotoId photo : listed) {
            try {
                fromReceiver.share(from, photo, stored.observedBy(), stored.observedOn());
            } catch (RuntimeException e) {
                methodObserver.noticeError("photoShareBack", e, Handling.SWALLOWED);
                continue;
            }
            try {
                toReceiver.withdraw(to, photo, stored.observedBy());
            } catch (RuntimeException e) {
                methodObserver.noticeError("photoWithdrawBack", e, Handling.SWALLOWED);
            }
        }
    }

    /**
     * Moves each shared photo's public listing from {@code from}'s page to {@code to}'s, before the journal is written:
     * shared with the new organism's domain first, then withdrawn from the old one's, so the photo is never off every
     * page. Both are idempotent, so a failure, noticed and rethrown with the journal unchanged, is finished by the same
     * correction again; a journal write that fails after them moves the listings back ({@link #moveListingsBack}).
     * Photos shared for one organism of one sighting are few: one share and one withdraw each.
     */
    private void moveListings(MethodObserver methodObserver, Sighting stored, EntityRef from, EntityRef to,
                              List<PhotoId> listed) {
        SharedPhotoReceiver toReceiver = receivers.forDomain(to.domain());
        SharedPhotoReceiver fromReceiver = receivers.forDomain(from.domain());
        methodObserver
                .state(s -> s
                        .notNull(toReceiver, "receiverForTo")
                        .notNull(fromReceiver, "receiverForFrom")
                        .notNull(stored.observedOn(), "observedOn"))
                .throwWhenInvalid();
        for (PhotoId photo : listed) {
            try {
                toReceiver.share(to, photo, stored.observedBy(), stored.observedOn());
            } catch (RuntimeException e) {
                methodObserver.noticeError("photoShare", e, Handling.RETHROWN);
                throw e;
            }
            try {
                fromReceiver.withdraw(from, photo, stored.observedBy());
            } catch (RuntimeException e) {
                methodObserver.noticeError("photoWithdraw", e, Handling.RETHROWN);
                throw e;
            }
        }
    }

    /** Whether {@code photo}'s share, of any status, is for {@code subject}. */
    private static boolean sharedFor(SightingPhoto photo, EntityRef subject) {
        return photo.share() != null && subject.equals(photo.share().subject());
    }

    /**
     * {@code stored} with {@code from} replaced by {@code to}: the participant takes {@code to}'s place, keeping its count
     * and stage, unless {@code to} already takes part, whose own count and stage win; every interaction end names
     * {@code to}, and one that would name it at both ends, or repeat another, goes.
     */
    private static Sighting replaced(Sighting stored, EntityRef from, EntityRef to) {
        boolean merging = stored.participants().stream().anyMatch(participant -> participant.subject().equals(to));
        List<Participant> participants = new ArrayList<>();
        for (Participant participant : stored.participants()) {
            if (!participant.subject().equals(from)) {
                participants.add(participant);
            } else if (!merging) {
                participants.add(new Participant(to, participant.count(), participant.stage()));
            }
        }
        Set<Interaction> interactions = new LinkedHashSet<>();
        for (Interaction interaction : stored.interactions()) {
            Interaction renamed = new Interaction(swap(interaction.subject(), from, to), interaction.kind(),
                    swap(interaction.object(), from, to));
            if (!renamed.subject().equals(renamed.object())) {
                interactions.add(renamed);
            }
        }
        return stored.withParticipants(List.copyOf(participants)).withInteractions(List.copyOf(interactions));
    }

    /**
     * {@code photo} showing {@code to} in place of {@code from}, each organism once; a share for {@code from} names
     * {@code to}, its status, instants and note unchanged: the same stored photo, with no second review.
     */
    private static SightingPhoto movedTo(SightingPhoto photo, EntityRef from, EntityRef to) {
        List<EntityRef> shows = photo.shows().stream()
                .map(shown -> swap(shown, from, to))
                .distinct()
                .toList();
        PhotoShare share = photo.share();
        PhotoShare followed = sharedFor(photo, from)
                ? new PhotoShare(to, share.status(), share.submittedOn(), share.reviewedOn(), share.note())
                : share;
        return photo.withShows(shows).withShare(followed);
    }

    private static EntityRef swap(EntityRef ref, EntityRef from, EntityRef to) {
        return ref.equals(from) ? to : ref;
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
        // The rows are gone and committed: the stored photos are best-effort now, released from one read. A failed
        // release leaves them stored, so it is counted, not thrown. A shared photo stays: its organism's public page
        // refers to the same stored photo.
        Set<PhotoId> stored = new LinkedHashSet<>();
        for (SightingPhoto photo : attached) {
            if (photo.share() == null || photo.share().status() != ShareStatus.SHARED) {
                stored.add(photo.photo());
            }
        }
        try {
            photoStore.releaseAll(stored);
        } catch (RuntimeException releaseFailure) {
            methodObserver.noticeError("photoRelease", releaseFailure, Handling.SWALLOWED);
        }
    }

    /**
     * The checks a new sighting passes before anything is written or spent: its {@code rules}, its participants
     * catalogued, and its place one the naturalist can name.
     */
    private void requireRecordable(MethodObserver methodObserver, Sighting sighting,
                                   Consumer<? extends Constraints> rules) {
        methodObserver.state(rules).throwWhenInvalid();
        requireKnown(methodObserver, sighting.observedBy(), sighting, EcologyEntries.participantSubjects(sighting),
                null);
    }

    private void requireKnown(MethodObserver methodObserver, NaturalistName viewer, Sighting sighting,
                              Set<EntityRef> subjects, @Nullable ZoneId keptZone) {
        Set<EntityRef> unknown = participants.unknown(subjects);
        methodObserver
                .state(s -> s.isTrue(unknown.isEmpty(), "participantsCatalogued"))
                .throwWhenInvalid(UnknownParticipantException::new);
        zones.require(methodObserver, viewer, sighting.zone(), sighting.subZone(), keptZone);
    }
}
