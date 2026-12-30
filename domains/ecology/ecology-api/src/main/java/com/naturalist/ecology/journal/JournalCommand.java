package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageUpload;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Namespace command for the journal sub-context — the single entry point for a naturalist to record, correct and
 * delete their own sightings, stakeouts, stories and sighting photos.
 *
 * <p>Every command that takes an id loads the entry and checks its owner before acting. A missing id and
 * another naturalist's id give the same {@link EntryNotFoundException}, whose message says neither, so a caller
 * learns nothing about which ids exist or who owns them. Each case is counted under its own name where it is
 * thrown ({@code entryFound}, {@code ownedByViewer}).
 */
public interface JournalCommand {

    SightingCommand sightings();

    StakeoutCommand stakeouts();

    StoryCommand stories();

    PhotoCommand photos();

    PendingIdentificationCommand identifications();

    /**
     * A naturalist's identification requests once submitted: try again, discard, and the upkeep the app runs (resume
     * after a restart, purge of old settled requests). Every command on one request is owner-only: a missing id and
     * another naturalist's id give the same {@link EntryNotFoundException}.
     */
    interface PendingIdentificationCommand {

        /** The most requests one naturalist may have {@code WAITING} at once; a submit beyond it is refused. */
        int MAX_WAITING = 3;

        /** How long a worker's claim holds before {@link #resume} hands the request out again. */
        Duration STALE_CLAIM = Duration.ofMinutes(10);

        /**
         * Asks again about a settled request ({@code NOT_KEPT} or {@code FAILED}) with {@code target}, as a new
         * submit: the request goes back to {@code WAITING} with its answer or failure cleared, and an
         * {@link IdentificationSubmitted} is published. It reuses the stored photo unless {@code newPhoto} is given,
         * which is stored stripped in its place; a request whose photo was deleted because it revealed an address
         * needs a new one ({@code photoGiven}).
         *
         * @throws EntryNotFoundException                 if no request has the id, or it is not the viewer's
         * @throws TooManyPendingIdentificationsException if the viewer already has {@link #MAX_WAITING} waiting
         * @throws InvariantViolationException            if the request is still waiting ({@code settled}), or has
         *                                                no photo and none is given ({@code photoGiven})
         */
        PendingIdentificationId retry(NaturalistName viewer, PendingIdentificationId id, String target,
                                      @Nullable ImageUpload newPhoto);

        /**
         * Deletes the request and its stored photo. A photo that cannot be deleted is counted and left behind; the
         * request is gone either way.
         *
         * @throws EntryNotFoundException if no request has the id, or it is not the viewer's
         */
        void discard(NaturalistName viewer, PendingIdentificationId id);

        /**
         * Publishes an {@link IdentificationSubmitted} for every request a worker may claim now: {@code WAITING},
         * and unclaimed or claimed longer than {@link #STALE_CLAIM} ago. Read a page at a time; claims nothing.
         */
        void resume();

        /** Deletes every settled request submitted before {@code before}, and its stored photo; waiting ones stay. */
        void purgeSettled(Instant before);
    }

    interface SightingCommand {

        /**
         * Records a sighting the naturalist made.
         *
         * @throws UnknownParticipantException if a participant is not in the catalogue
         * @throws UnknownZoneException        if the zone is unknown, or the sub-zone is not in the zone
         */
        SightingId record(NaturalistName naturalist, List<Participant> participants, List<Interaction> interactions,
                          Instant observedOn, @Nullable ZoneId zone, @Nullable SubZoneName subZone,
                          @Nullable String notes);

        /**
         * Submits a sighting with one participant to be identified from a photo ({@code row}) beside the ones found by
         * search ({@code searched}, which may be empty). Nothing is identified here: every check {@link #record}
         * makes, but that there is a participant, runs first, and the photo must be one the image store can keep;
         * then the photo is stored stripped of its metadata and the request saved as {@code WAITING}, and an
         * {@link IdentificationSubmitted} is published for the worker that asks the model later. The worker records
         * the sighting from the request exactly as submitted (see {@link PendingIdentification}).
         *
         * <p>{@code area} is the sighting's own grid area: the cell given, else the one read from the photo's
         * location before its metadata is stripped. The row's {@code location} and {@code area} are context for the
         * model only.
         *
         * @return the request, which the naturalist follows through {@link JournalQuery#identifications()}
         * @throws TooManyPendingIdentificationsException if the naturalist already has
         *                                                {@link PendingIdentificationCommand#MAX_WAITING} waiting
         * @throws UnknownParticipantException            if a searched participant is not in the catalogue
         * @throws UnknownZoneException                   if the zone is unknown, or the sub-zone is not in the zone
         */
        PendingIdentificationId recordIdentified(NaturalistName naturalist, List<Participant> searched,
                                                 List<Interaction> interactions, Instant observedOn,
                                                 @Nullable ZoneId zone, @Nullable SubZoneName subZone,
                                                 @Nullable GridCell area, @Nullable String notes, IdentifyRow row);

        /**
         * Submits the viewer's own sighting, corrected by {@code change}, to have one participant identified from a
         * photo, as {@link #recordIdentified} does: the corrected sighting is checked as
         * {@link #correct(NaturalistName, SightingId, UnaryOperator)} checks it, and nothing about the sighting is
         * written now. The request remembers the corrected sighting; the worker writes it once the model answers. A
         * sighting carries one identification: one that already has it is refused, and so is one that would take
         * away a participant a photo is submitted or shared for.
         *
         * @throws EntryNotFoundException                 if no sighting has the id, or it is not the viewer's
         * @throws AlreadyIdentifiedException             if the sighting already carries an identification
         * @throws ShareSubjectRemovedException           if it takes away the participant a photo is submitted or
         *                                                shared for
         * @throws TooManyPendingIdentificationsException if the viewer already has
         *                                                {@link PendingIdentificationCommand#MAX_WAITING} waiting
         * @throws UnknownParticipantException            if a participant the correction adds is not in the catalogue
         * @throws UnknownZoneException                   if the zone is unknown, or the sub-zone is not in the zone
         */
        PendingIdentificationId correctIdentified(NaturalistName viewer, SightingId id,
                                                  UnaryOperator<Sighting> change, IdentifyRow row);

        /**
         * Replaces a stored sighting with the corrected one: same id, same owner. A participant it takes away goes from
         * its photos' tags, and a returned share for it is cleared; one a photo is submitted or shared for may not be
         * taken away ({@code shareSubjectKept}), and nothing is written.
         *
         * @throws EntryNotFoundException       if no sighting has the id, or it is not the viewer's
         * @throws ShareSubjectRemovedException if it takes away the participant a photo is submitted or shared for
         */
        void correct(NaturalistName viewer, Sighting corrected);

        /**
         * Loads the viewer's own sighting once, applies {@code change} to it and stores the result: the way a
         * caller that has not read the sighting corrects it, without a second read of its own. The change may
         * not move the sighting to another owner. Photo tags and shares follow the correction as in
         * {@link #correct(NaturalistName, Sighting)}.
         *
         * @throws EntryNotFoundException       if no sighting has the id, or it is not the viewer's
         * @throws ShareSubjectRemovedException if it takes away the participant a photo is submitted or shared for
         * @throws UnknownParticipantException  if a participant the correction adds is not in the catalogue
         * @throws UnknownZoneException         if the zone is unknown, or the sub-zone is not in the zone
         */
        void correct(NaturalistName viewer, SightingId id, UnaryOperator<Sighting> change);

        /**
         * Corrects the identification of one participant: replaces {@code from} with {@code to} everywhere in the viewer's
         * own sighting, in one journal transaction: the participant (merged into {@code to} when it already takes part,
         * whose count and stage win), every interaction end (an interaction that would name {@code to} at both ends, or
         * repeat another, goes), and every photo's tags. A photo shared for {@code from} follows it: a submitted or
         * returned share names {@code to}, status unchanged; a shared one moves its public listing before the journal is
         * written, first shared with {@code to}'s organism domain, then withdrawn from {@code from}'s, the same stored
         * photo throughout and no second review. {@code to} may be in another domain and at any rank (species to genus
         * or family is the "less sure" correction).
         *
         * <p>A failure once the listing has started to move is counted and rethrown with the journal unchanged; the
         * organism domains' share and withdraw are idempotent, so the same correction again finishes the move.
         *
         * @throws EntryNotFoundException      if no sighting has the id, or it is not the viewer's
         * @throws UnknownParticipantException if {@code to} is not in the catalogue
         * @throws InvariantViolationException if {@code from} is not a participant, or {@code to} is {@code from}
         *                                     ({@code fromIsParticipant}, {@code toDiffers}); nothing is written
         */
        void correctIdentification(NaturalistName viewer, SightingId id, EntityRef from, EntityRef to);

        /**
         * Corrects the identification of one participant to the organism {@code to} names once the sighting is read: as
         * {@link #correctIdentification(NaturalistName, SightingId, EntityRef, EntityRef)}, but {@code to} is asked only
         * after the sighting is found to be the viewer's and {@code from} to take part in it, so work it does (cataloguing
         * an EOL page, which may charge the naturalist) is never done for a correction the journal refuses. The sighting
         * is read once. Whatever {@code to} throws reaches the caller as thrown, and nothing is written.
         *
         * @throws EntryNotFoundException      if no sighting has the id, or it is not the viewer's; {@code to} is not asked
         * @throws InvariantViolationException if {@code from} is not a participant ({@code fromIsParticipant}; {@code to}
         *                                     is not asked), or {@code to} answers {@code from} ({@code toDiffers}) or
         *                                     an organism that is not a well-formed reference ({@code landed}); nothing
         *                                     is written
         * @throws UnknownParticipantException if the organism {@code to} answers is not in the catalogue
         */
        void correctIdentification(NaturalistName viewer, SightingId id, EntityRef from, Supplier<EntityRef> to);

        /**
         * Deletes the sighting and its photo rows, then releases its photos from the photo store, but a shared one, which
         * stays stored and public for its organism's page. A story that linked it loses the link.
         *
         * @throws EntryNotFoundException if no sighting has the id, or it is not the viewer's
         */
        void delete(NaturalistName viewer, SightingId id);
    }

    interface StakeoutCommand {

        /**
         * Records a stakeout the naturalist made: its info and its finds, written as a unit. Build an organism's with
         * {@link StakeoutInfo#of} and {@link StakeoutFind#of} on the info's id, a zone's with
         * {@link StakeoutInfo#ofZone} and {@link StakeoutFind#spotted}, then {@link Stakeout#of}; it must be the
         * naturalist's own ({@code recordedByObserver}). Blank notes are stored as none.
         *
         * @throws UnknownParticipantException if the watched organism or a named find is not in the catalogue
         * @throws UnknownZoneException        if the naturalist may not use the zone, or the sub-zone is not in it
         */
        StakeoutId record(NaturalistName naturalist, Stakeout stakeout);

        /**
         * Replaces a stored stakeout with the corrected one, as a unit: its info is updated and its finds replaced.
         * Same id, same owner.
         *
         * @throws EntryNotFoundException      if no stakeout has the id, or it is not the viewer's
         * @throws InvariantViolationException if the correction turns an organism's stakeout into a zone's, or the
         *                                     reverse ({@code targetKindUnchanged})
         */
        void correct(NaturalistName viewer, Stakeout corrected);

        /**
         * Loads the viewer's own stakeout once, applies {@code change} to it and stores the result, as
         * {@link SightingCommand#correct(NaturalistName, SightingId, UnaryOperator)} does for a sighting.
         *
         * @throws EntryNotFoundException      if no stakeout has the id, or it is not the viewer's
         * @throws InvariantViolationException if the change turns an organism's stakeout into a zone's, or the
         *                                     reverse ({@code targetKindUnchanged})
         * @throws UnknownParticipantException if the watched organism or a named find is not in the catalogue
         * @throws UnknownZoneException        if the zone is unknown, or the sub-zone is not in the zone
         */
        void correct(NaturalistName viewer, StakeoutId id, UnaryOperator<Stakeout> change);

        /**
         * Deletes the stakeout as a unit: its finds, the story links to it, and its info.
         *
         * @throws EntryNotFoundException if no stakeout has the id, or it is not the viewer's
         */
        void delete(NaturalistName viewer, StakeoutId id);
    }

    interface StoryCommand {

        /** @throws EntryNotFoundException if a linked sighting or stakeout does not exist or is not the writer's */
        StoryId write(NaturalistName naturalist, String title, String body, List<SightingId> sightings,
                      List<StakeoutId> stakeouts);

        /**
         * @throws EntryNotFoundException if no story has the id, or it is not the viewer's, or a linked sighting
         *                                or stakeout does not exist or is not the viewer's
         */
        void revise(NaturalistName viewer, Story revised);

        /**
         * Loads the viewer's own story once, applies {@code change} to it and stores the result, as
         * {@link SightingCommand#correct(NaturalistName, SightingId, UnaryOperator)} does for a sighting.
         *
         * @throws EntryNotFoundException if no story has the id, or it is not the viewer's, or a linked sighting
         *                                or stakeout does not exist or is not the viewer's
         */
        void revise(NaturalistName viewer, StoryId id, UnaryOperator<Story> change);

        /** @throws EntryNotFoundException if no story has the id, or it is not the viewer's */
        void delete(NaturalistName viewer, StoryId id);
    }

    interface PhotoCommand {

        /**
         * Stores the upload once in the photo store (metadata stripped, private to the viewer) and attaches it to the
         * viewer's sighting. A sighting of exactly
         * one participant tags the photo with it; any other leaves the photo untagged.
         *
         * @throws EntryNotFoundException if no sighting has the id, or it is not the viewer's
         */
        SightingPhotoId add(NaturalistName viewer, SightingId sighting, ImageUpload upload);

        /**
         * Stores each upload as {@link #add} does, reading the sighting once. An upload the store refuses, or cannot take
         * because its write cap is full, is skipped (counted where it happens) and the rest still go in.
         *
         * @return the ids of the photos stored, in upload order
         * @throws EntryNotFoundException if no sighting has the id, or it is not the viewer's
         */
        List<SightingPhotoId> addAll(NaturalistName viewer, SightingId sighting, List<ImageUpload> uploads);

        /**
         * Removes the photo row, then releases the photo from the photo store, unless it is shared: a shared photo stays
         * stored and public for its organism's page.
         *
         * @throws EntryNotFoundException if no photo has the id, or its sighting is not the viewer's
         */
        void remove(NaturalistName viewer, SightingPhotoId photo);

        /**
         * Replaces which of its sighting's participants the photo shows. A returned share whose organism it no longer
         * shows is cleared; the organism a photo is submitted or shared for may not be dropped
         * ({@code shareSubjectKept}).
         *
         * @param sighting the sighting the photo is addressed through
         * @throws EntryNotFoundException       if no photo has the id, the photo is not a photo of {@code sighting}, or
         *                                      its sighting is not the viewer's
         * @throws ShareSubjectRemovedException if it drops the organism the photo is submitted or shared for
         * @throws InvariantViolationException  if a tag is not a participant of the photo's sighting
         */
        void tag(NaturalistName viewer, SightingId sighting, SightingPhotoId photo, List<EntityRef> shows);

        /**
         * Submits the photo for review, to appear on the public page of {@code subject}, which the photo must show
         * ({@code subjectShown}). A photo not yet submitted, or one the reviewer returned, may be submitted; one under
         * review or already shared may not ({@code notAlreadySubmitted}). Nothing is published until a reviewer
         * approves it.
         *
         * @throws EntryNotFoundException      if no photo has the id, or its sighting is not the viewer's
         * @throws InvariantViolationException if the photo does not show {@code subject}, or is submitted or shared
         */
        void submit(NaturalistName viewer, SightingPhotoId photo, EntityRef subject);
    }
}
