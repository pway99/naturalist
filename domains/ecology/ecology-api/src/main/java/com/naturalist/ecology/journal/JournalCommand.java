package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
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
         * Records a sighting with one participant identified from a photo ({@code row}) beside the ones found by
         * search ({@code searched}, which may be empty). In order: every check {@link #record} makes, but that there
         * is a participant, so a mistake never spends an identification; then one identification that keeps only
         * the name; a reply that is not kept answers {@link IdentifiedSighting.NotKept} and writes nothing. A kept
         * one becomes a participant with the row's count and stage, merged into a searched participant naming the
         * same entry (whose count and stage win where set); the sighting is recorded carrying the model's
         * identification, and the row's photo is added to it showing that participant. Interactions are checked
         * against the searched participants only: the identified one has no name until the model answers.
         *
         * <p>{@code area} is the sighting's own grid area, stored on it like the zone and sub-zone (the identify page
         * passes the cell the naturalist typed, else the one read from the photo's location; the sighting form has no
         * area input and passes none). It is private to the owner with the rest of the sighting. The row's
         * {@code location} words are context for the model only and never stored.
         *
         * <p>The sighting and its photo are written one after the other, not in one transaction: a photo that then
         * cannot be kept, for any reason, is counted and left out, and the sighting stays recorded, so a save never
         * spends a second identification.
         *
         * <p>The identification's own refusals (rate, budget, busy, unplaceable) propagate as the identification
         * pipeline throws them, with nothing written.
         *
         * @throws UnknownParticipantException if a searched participant is not in the catalogue
         * @throws UnknownZoneException        if the zone is unknown, or the sub-zone is not in the zone
         */
        IdentifiedSighting recordIdentified(NaturalistName naturalist, List<Participant> searched,
                                            List<Interaction> interactions, Instant observedOn,
                                            @Nullable ZoneId zone, @Nullable SubZoneName subZone,
                                            @Nullable GridCell area, @Nullable String notes, IdentifyRow row);

        /**
         * Applies {@code change} to the viewer's own sighting, as
         * {@link #correct(NaturalistName, SightingId, UnaryOperator)} does, and adds one participant identified from
         * a photo, in the same order of steps as {@link #recordIdentified}: the corrected sighting is checked before
         * the identification, and a reply that is not kept changes nothing. A sighting carries one identification:
         * one that already has it is refused before anything is spent, and so is one that would take away a
         * participant a photo is submitted or shared for.
         *
         * @throws EntryNotFoundException       if no sighting has the id, or it is not the viewer's
         * @throws AlreadyIdentifiedException   if the sighting already carries an identification
         * @throws ShareSubjectRemovedException if it takes away the participant a photo is submitted or shared for
         * @throws UnknownParticipantException  if a participant the correction adds is not in the catalogue
         * @throws UnknownZoneException         if the zone is unknown, or the sub-zone is not in the zone
         */
        IdentifiedSighting correctIdentified(NaturalistName viewer, SightingId id, UnaryOperator<Sighting> change,
                                             IdentifyRow row);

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
         * Records a stakeout the naturalist made: its info and its finds, written as a unit. Build it with
         * {@link StakeoutInfo#of}, {@link StakeoutFind#of} on the info's id, and {@link Stakeout#of}; it must be the
         * naturalist's own ({@code recordedByObserver}). Blank notes are stored as none.
         *
         * @throws UnknownParticipantException if the target or a find is not in the catalogue
         * @throws UnknownZoneException        if the zone is unknown, or the sub-zone is not in the zone
         */
        StakeoutId record(NaturalistName naturalist, Stakeout stakeout);

        /**
         * Replaces a stored stakeout with the corrected one, as a unit: its info is updated and its finds replaced.
         * Same id, same owner.
         *
         * @throws EntryNotFoundException if no stakeout has the id, or it is not the viewer's
         */
        void correct(NaturalistName viewer, Stakeout corrected);

        /**
         * Loads the viewer's own stakeout once, applies {@code change} to it and stores the result, as
         * {@link SightingCommand#correct(NaturalistName, SightingId, UnaryOperator)} does for a sighting.
         *
         * @throws EntryNotFoundException      if no stakeout has the id, or it is not the viewer's
         * @throws UnknownParticipantException if the target or a find is not in the catalogue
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
