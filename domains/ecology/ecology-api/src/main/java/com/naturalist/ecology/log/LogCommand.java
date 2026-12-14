package com.naturalist.ecology.log;

import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.WatchId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageUpload;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Namespace command for the log sub-context — the single entry point for a naturalist to record, correct and
 * delete their own sightings, watches, stories and sighting photos.
 *
 * <p>Every command that takes an id loads the entry and checks its owner before acting. A missing id and
 * another naturalist's id give the same {@link EntryNotFoundException}, whose message says neither, so a caller
 * learns nothing about which ids exist or who owns them. Each case is counted under its own name where it is
 * thrown ({@code entryFound}, {@code ownedByViewer}).
 */
public interface LogCommand {

    SightingCommand sightings();

    WatchCommand watches();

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

    interface WatchCommand {

        /**
         * Records a timed watch the naturalist made.
         *
         * @throws UnknownParticipantException if the target or a find is not in the catalogue
         * @throws UnknownZoneException        if the zone is unknown, or the sub-zone is not in the zone
         */
        WatchId record(NaturalistName naturalist, Participant target, Instant startedOn, Duration duration,
                       List<Watch.Found> found, @Nullable ZoneName zone, @Nullable SubZoneName subZone,
                       @Nullable String notes);

        /** @throws EntryNotFoundException if no watch has the id, or it is not the viewer's */
        void correct(NaturalistName viewer, Watch corrected);

        /**
         * Loads the viewer's own watch once, applies {@code change} to it and stores the result, as
         * {@link SightingCommand#correct(NaturalistName, SightingId, UnaryOperator)} does for a sighting.
         *
         * @throws EntryNotFoundException      if no watch has the id, or it is not the viewer's
         * @throws UnknownParticipantException if the target or a find is not in the catalogue
         * @throws UnknownZoneException        if the zone is unknown, or the sub-zone is not in the zone
         */
        void correct(NaturalistName viewer, WatchId id, UnaryOperator<Watch> change);

        /**
         * Deletes the watch. A story that linked it loses the link.
         *
         * @throws EntryNotFoundException if no watch has the id, or it is not the viewer's
         */
        void delete(NaturalistName viewer, WatchId id);
    }

    interface StoryCommand {

        /** @throws EntryNotFoundException if a linked sighting or watch does not exist or is not the writer's */
        StoryId write(NaturalistName naturalist, String title, String body, List<SightingId> sightings,
                      List<WatchId> watches);

        /**
         * @throws EntryNotFoundException if no story has the id, or it is not the viewer's, or a linked sighting
         *                                or watch does not exist or is not the viewer's
         */
        void revise(NaturalistName viewer, Story revised);

        /**
         * Loads the viewer's own story once, applies {@code change} to it and stores the result, as
         * {@link SightingCommand#correct(NaturalistName, SightingId, UnaryOperator)} does for a sighting.
         *
         * @throws EntryNotFoundException if no story has the id, or it is not the viewer's, or a linked sighting
         *                                or watch does not exist or is not the viewer's
         */
        void revise(NaturalistName viewer, StoryId id, UnaryOperator<Story> change);

        /** @throws EntryNotFoundException if no story has the id, or it is not the viewer's */
        void delete(NaturalistName viewer, StoryId id);
    }

    interface PhotoCommand {

        /**
         * Stores the upload (metadata stripped) and attaches it to the viewer's sighting.
         *
         * @throws EntryNotFoundException if no sighting has the id, or it is not the viewer's
         */
        SightingPhotoId add(NaturalistName viewer, SightingId sighting, ImageUpload upload);

        /**
         * Removes the photo row and its stored file.
         *
         * @throws EntryNotFoundException if no photo has the id, or its sighting is not the viewer's
         */
        void remove(NaturalistName viewer, SightingPhotoId photo);
    }
}
