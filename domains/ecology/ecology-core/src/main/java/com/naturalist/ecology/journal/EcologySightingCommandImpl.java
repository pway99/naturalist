package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.SightingId;
import com.naturalist.identification.IdentificationOutcome;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageUpload;
import com.naturalist.photos.PhotoCommand;
import com.naturalist.photos.PhotoId;
import com.naturalist.resilience.BulkheadFullException;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Records, corrects and deletes a naturalist's own sightings. Every refusal is counted and thrown before
 * anything is written; a delete releases the stored photos only after the database work has committed. A sighting
 * with a participant to be identified from a photo is checked whole, then saved as a request for the worker that asks
 * the model; nothing is identified here. The worker hands a kept answer back to {@link #recordKept}.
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
    private final EcologySharedPhotoReceivers receivers;
    private final EcologyPendingIdentifications pendingIdentifications;
    private final EcologyPhotoCommandImpl photoCommand;
    private final EcologyRecordKeptIdentificationTransaction keptTransaction;

    EcologySightingCommandImpl(JournalRepository.SightingRepository sightings,
                               JournalRepository.SightingPhotoRepository photos,
                               EcologyCorrectSightingTransaction correctTransaction,
                               EcologyDeleteSightingTransaction deleteTransaction,
                               EcologyParticipants participants, EcologyZones zones, PhotoCommand photoStore,
                               EcologySharedPhotoReceivers receivers,
                               EcologyPendingIdentifications pendingIdentifications,
                               EcologyPhotoCommandImpl photoCommand,
                               EcologyRecordKeptIdentificationTransaction keptTransaction) {
        this.sightings = Objects.requireNonNull(sightings, "sightings");
        this.photos = Objects.requireNonNull(photos, "photos");
        this.correctTransaction = Objects.requireNonNull(correctTransaction, "correctTransaction");
        this.deleteTransaction = Objects.requireNonNull(deleteTransaction, "deleteTransaction");
        this.participants = Objects.requireNonNull(participants, "participants");
        this.zones = Objects.requireNonNull(zones, "zones");
        this.photoStore = Objects.requireNonNull(photoStore, "photoStore");
        this.receivers = Objects.requireNonNull(receivers, "receivers");
        this.pendingIdentifications = Objects.requireNonNull(pendingIdentifications, "pendingIdentifications");
        this.photoCommand = Objects.requireNonNull(photoCommand, "photoCommand");
        this.keptTransaction = Objects.requireNonNull(keptTransaction, "keptTransaction");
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
    public PendingIdentificationId recordIdentified(NaturalistName naturalist, List<Participant> searched,
                                                    List<Interaction> interactions, Instant observedOn,
                                                    @Nullable ZoneId zone, @Nullable SubZoneName subZone,
                                                    @Nullable GridCell area, @Nullable String notes,
                                                    IdentifyRow row) {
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
        // the EXIF is read for the cell, then gone: the stored photo carries no metadata
        GridCell sightingArea = GridCell.resolve(area, row.photo());
        // the interactions name only searched participants: the identified one has no name until the model answers
        Sighting awaiting = new Sighting(SightingId.create(), naturalist, searched, interactions, observedOn, zone,
                subZone, sightingArea, StringUtils.defaultIfBlank(notes, null), null);
        requireRecordable(methodObserver, awaiting, awaiting.invariantsAwaitingIdentified());
        return submit(awaiting, null, row);
    }

    @Override
    public PendingIdentificationId correctIdentified(NaturalistName viewer, SightingId id,
                                                     UnaryOperator<Sighting> change, IdentifyRow row) {
        MethodObserver methodObserver = observer.forMethod("correctIdentified");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .entityId(id, "id")
                .notNull(change, "change")
                .valueObject(row, "row"))
                .throwWhenInvalid();
        Optional<Sighting> found = sightings.getByName(id);
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().observedBy()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        Sighting stored = found.get();
        // the change sees the stored sighting first, so a caller that shows its form again needs no second read
        Sighting awaiting = change.apply(stored);
        // one identification per sighting: a sighting that has one is refused before another is asked for
        methodObserver.state(s -> s
                .isTrue(stored.identification() == null, "notYetIdentified"))
                .throwWhenInvalid(AlreadyIdentifiedException::new);
        methodObserver.state(s -> s.notNull(awaiting, "corrected")).throwWhenInvalid();
        methodObserver.state(awaiting.invariantsAwaitingIdentified()).throwWhenInvalid();
        requireCorrectable(methodObserver, stored, awaiting);
        return submit(awaiting, id, row);
    }

    /**
     * Saves the checked sighting, still awaiting its identified participant, as a {@code WAITING} request and
     * publishes it: the cap first, then the photo stripped and stored, then the request. Nothing is identified here.
     */
    private PendingIdentificationId submit(Sighting awaiting, @Nullable SightingId correcting, IdentifyRow row) {
        pendingIdentifications.requireBelowCap(awaiting.observedBy());
        FileName photo = pendingIdentifications.storePhoto(row.photo().withoutMetadata());
        PendingIdentification request = new PendingIdentification(PendingIdentificationId.create(),
                awaiting.observedBy(), awaiting.participants(), awaiting.interactions(), awaiting.observedOn(),
                awaiting.zone(), awaiting.subZone(), awaiting.area(), awaiting.notes(), row.target().strip(),
                row.count(), row.stage(), StringUtils.defaultIfBlank(row.location(), null), correcting, photo,
                PendingIdentification.Status.WAITING, pendingIdentifications.now(), null, null, null);
        pendingIdentifications.submitNew(request);
        return request.id();
    }

    /**
     * Records the kept answer of a claimed request: in one transaction the request is deleted and the sighting it
     * describes inserted, or the sighting it corrects corrected, with the identified participant and the model's
     * identification; after the commit {@code photo} is added showing that participant. Every check the submit ran is
     * run again first, for the zone, the participants or the corrected sighting may have changed while the model
     * worked: a request that can no longer be recorded throws its refusal, an {@code InvariantViolationException},
     * with nothing written. A request discarded meanwhile throws {@link PendingIdentificationGoneException}, with
     * nothing written. Refusals and failures are counted under {@code recordKept}. Answers the recorded sighting's id.
     */
    SightingId recordKept(PendingIdentification request, IdentificationOutcome.Received received, ImageUpload photo) {
        MethodObserver methodObserver = observer.forMethod("recordKept");
        methodObserver.arguments(i -> i
                .namedEntity(request, "request")
                .valueObject(received, "received")
                .valueObject(photo, "photo"))
                .throwWhenInvalid();
        Sighting written = request.correcting() == null
                ? insertKept(methodObserver, request, received)
                : correctKept(methodObserver, request, received);
        addPhoto(methodObserver, written, photo, received.landing());
        return written.id();
    }

    private Sighting insertKept(MethodObserver methodObserver, PendingIdentification request,
                                IdentificationOutcome.Received received) {
        Sighting awaiting = new Sighting(SightingId.create(), request.naturalist(), request.searched(),
                request.interactions(), request.observedOn(), request.zone(), request.subZone(), request.area(),
                request.notes(), null);
        requireRecordable(methodObserver, awaiting, awaiting.invariantsAwaitingIdentified());
        Sighting sighting = withIdentified(awaiting, received, request);
        KeptIdentification kept = new KeptIdentification(request.id(), sighting, Boolean.FALSE, List.of());
        methodObserver.state(s -> s.aggregate(kept, "kept")).throwWhenInvalid();
        keptTransaction.execute(kept);
        return sighting;
    }

    private Sighting correctKept(MethodObserver methodObserver, PendingIdentification request,
                                 IdentificationOutcome.Received received) {
        Optional<Sighting> found = sightings.getByName(request.correcting());
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(request.naturalist().equals(found.get().observedBy()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        Sighting stored = found.get();
        // one identification per sighting: one identified since the request was submitted is not identified again
        methodObserver.state(s -> s
                .isTrue(stored.identification() == null, "notYetIdentified"))
                .throwWhenInvalid(AlreadyIdentifiedException::new);
        Sighting awaiting = new Sighting(stored.id(), stored.observedBy(), request.searched(), request.interactions(),
                request.observedOn(), request.zone(), request.subZone(), request.area(), request.notes(), null);
        methodObserver.state(awaiting.invariantsAwaitingIdentified()).throwWhenInvalid();
        List<SightingPhoto> attached = requireCorrectable(methodObserver, stored, awaiting);
        Sighting corrected = withIdentified(awaiting, received, request);
        KeptIdentification kept = new KeptIdentification(request.id(), corrected, Boolean.TRUE,
                retagged(corrected, attached));
        methodObserver.state(s -> s.aggregate(kept, "kept")).throwWhenInvalid();
        keptTransaction.execute(kept);
        return corrected;
    }

    /**
     * {@code awaiting} with the identified participant and the model's identification. The identified participant
     * takes the request's count and stage; when a searched participant already names the same entry the two are one,
     * the searched one's count and stage winning where set.
     */
    private static Sighting withIdentified(Sighting awaiting, IdentificationOutcome.Received received,
                                           PendingIdentification request) {
        EntityRef landing = received.landing();
        List<Participant> merged = new ArrayList<>();
        boolean found = false;
        for (Participant participant : awaiting.participants()) {
            if (participant.subject().equals(landing)) {
                found = true;
                merged.add(new Participant(landing,
                        participant.count() != null ? participant.count() : request.count(),
                        participant.stage() != null ? participant.stage() : request.stage()));
            } else {
                merged.add(participant);
            }
        }
        if (!found) {
            merged.add(new Participant(landing, request.count(), request.stage()));
        }
        return awaiting.withParticipants(List.copyOf(merged)).withIdentification(received.identification());
    }

    /**
     * Adds the request's photo to the saved sighting, showing the identified participant. The sighting is already
     * written and the identification spent, so any failure to keep the photo is counted and the photo left out: the
     * sighting stays.
     */
    private void addPhoto(MethodObserver methodObserver, Sighting sighting, ImageUpload photo, EntityRef landing) {
        try {
            photoCommand.storeShowing(sighting, photo, List.of(landing));
        } catch (BulkheadFullException busy) {
            methodObserver.refused("notBusy").observe(Level.WARN);
        } catch (RuntimeException notKept) {
            // the store refused it or failed, or its row failed: the stored photo is already released
            methodObserver.noticeError("photoStore", notKept, Handling.SWALLOWED);
        }
    }

    @Override
    public void correct(NaturalistName viewer, Sighting corrected) {
        MethodObserver methodObserver = observer.forMethod("correct");
        methodObserver.arguments(i -> i
                .identifier(viewer, "viewer")
                .namedEntity(corrected, "corrected"))
                .throwWhenInvalid();
        Optional<Sighting> found = sightings.getByName(corrected.id());
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().observedBy()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        Sighting stored = found.get();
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
        Optional<Sighting> found = sightings.getByName(id);
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().observedBy()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        Sighting stored = found.get();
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
        SightingCorrection correction = new SightingCorrection(corrected, retagged(corrected, attached));
        methodObserver.state(s -> s.aggregate(correction, "correction")).throwWhenInvalid();
        correctTransaction.execute(correction);
    }

    /**
     * The attached photos whose tags a correction prunes: a photo stops showing a participant the correction takes away,
     * and a returned share for it goes; one that showed nothing stays untagged.
     */
    private static List<SightingPhoto> retagged(Sighting corrected, List<SightingPhoto> attached) {
        Set<EntityRef> kept = EcologyEntries.participantSubjects(corrected);
        return attached.stream()
                .filter(photo -> !kept.containsAll(photo.shows()))
                .map(photo -> photo.retag(photo.shows().stream().filter(kept::contains).toList()))
                .toList();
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
        Optional<Sighting> found = sightings.getByName(id);
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().observedBy()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        Sighting stored = found.get();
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
        Optional<Sighting> found = sightings.getByName(id);
        methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(viewer.equals(found.get().observedBy()), "ownedByViewer")))
                .throwWhenInvalid(EntryNotFoundException::new);
        Sighting sighting = found.get();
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
        EcologyZones.Place place = zones.place(viewer, sighting.zone(), sighting.subZone(), keptZone);
        methodObserver
                .state(s -> s
                        .when(sighting.zone() != null, c -> c.isTrue(place.zoneKnown(), "zoneExists"))
                        .when(sighting.subZone() != null, c -> c.isTrue(place.subZoneInZone(), "subZoneInZone")))
                .throwWhenInvalid(UnknownZoneException::new);
    }
}
