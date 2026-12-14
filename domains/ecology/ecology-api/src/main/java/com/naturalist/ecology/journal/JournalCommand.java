package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageUpload;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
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
                          Instant observedOn, @Nullable ZoneName zone, @Nullable SubZoneName subZone,
                          @Nullable String notes);

        /**
         * Replaces a stored sighting with the corrected one: same id, same owner.
         *
         * @throws EntryNotFoundException if no sighting has the id, or it is not the viewer's
         */
        void correct(NaturalistName viewer, Sighting corrected);

        /**
         * Loads the viewer's own sighting once, applies {@code change} to it and stores the result: the way a
         * caller that has not read the sighting corrects it, without a second read of its own. The change may
         * not move the sighting to another owner.
         *
         * @throws EntryNotFoundException      if no sighting has the id, or it is not the viewer's
         * @throws UnknownParticipantException if a participant is not in the catalogue
         * @throws UnknownZoneException        if the zone is unknown, or the sub-zone is not in the zone
         */
        void correct(NaturalistName viewer, SightingId id, UnaryOperator<Sighting> change);

        /**
         * Deletes the sighting, its photo rows and its stored photo files. A story that linked it loses the link.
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
         * Stores the upload (metadata stripped) and attaches it to the viewer's sighting. A sighting of exactly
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
         * Removes the photo row and its stored file.
         *
         * @throws EntryNotFoundException if no photo has the id, or its sighting is not the viewer's
         */
        void remove(NaturalistName viewer, SightingPhotoId photo);

        /**
         * Replaces which of its sighting's participants the photo shows.
         *
         * @param sighting the sighting the photo is addressed through
         * @throws EntryNotFoundException      if no photo has the id, the photo is not a photo of {@code sighting}, or
         *                                     its sighting is not the viewer's
         * @throws InvariantViolationException if a tag is not a participant of the photo's sighting
         */
        void tag(NaturalistName viewer, SightingId sighting, SightingPhotoId photo, List<EntityRef> shows);
    }
}
