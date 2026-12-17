package com.naturalist.ecology.journal;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.EntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.ecology.journal.JournalEntityCollections.PendingIdentificationCollection;
import com.naturalist.ecology.journal.JournalEntityCollections.SightingCollection;
import com.naturalist.ecology.journal.JournalEntityCollections.SightingPhotoCollection;
import com.naturalist.ecology.journal.JournalEntityCollections.StoryCollection;
import com.naturalist.ecology.journal.JournalEntityCollections.StakeoutCollection;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.zone.ZoneId;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Namespace query for the journal sub-context — the single entry point for reading a naturalist's sightings,
 * stakeouts, stories and sighting photos.
 *
 * <pre>{@code
 * journalQuery.sightings().forNaturalist(naturalist, PageRequest.console(0));
 * journalQuery.stakeouts().forNaturalistAndParticipants(naturalist, Set.of(subject));
 * journalQuery.photos().forSightings(sightingIds);
 * journalQuery.timeline().page(naturalist, cursor, 25);
 * }</pre>
 *
 * The sighting, story and photo queries inherit {@code findByNameSet} and {@code findPage}, which read by id and are
 * not scoped to an owner: they serve the commands that load an entry to check who owns it. The stakeout query
 * inherits neither. Every read on behalf of a signed-in naturalist is one of the {@code forNaturalist...} methods.
 */
public interface JournalQuery {

    SightingQuery sightings();

    StakeoutQuery stakeouts();

    StoryQuery stories();

    SightingPhotoQuery photos();

    TimelineQuery timeline();

    PendingIdentificationQuery identifications();

    /** A naturalist's identification requests not yet settled into a sighting: waiting, not kept or failed. */
    interface PendingIdentificationQuery {

        /** One page of the naturalist's own requests, newest submitted first. */
        PendingIdentificationCollection forNaturalist(NaturalistName naturalist, PageRequest request);

        /**
         * The naturalist's own request, or empty when no request has the id or it is another naturalist's: one
         * answer for both.
         */
        Optional<PendingIdentification> forNaturalistAndId(NaturalistName naturalist, PendingIdentificationId id);
    }

    /** The whole journal, all three kinds in one newest-first list: what {@code /journal} pages through. */
    interface TimelineQuery {

        /**
         * One page of the naturalist's journal after {@code cursor} (from the newest when it is null): at most
         * {@code size} sightings, stakeouts and stories merged newest first, from one read of each kind. An entry that
         * is not well formed is left out, counted at WARN. The answer's {@code older} is the position of the page's
         * last entry when a kept entry lies beyond the page, and null on the last page.
         *
         * @param size how many entries a page holds, 1 to {@link JournalTimeline#MAX_SIZE}
         */
        JournalTimeline page(NaturalistName owner, @Nullable JournalCursor cursor, Integer size);
    }

    interface SightingQuery extends EntityQuery<SightingId, Sighting, SightingCollection> {

        /**
         * Up to {@code limit} of the naturalist's sightings after {@code cursor} in the journal's newest-first order, or from
         * the newest when the cursor is null: the read behind one page of the whole journal.
         */
        List<Sighting> olderThan(NaturalistName observedBy, @Nullable JournalCursor cursor, Integer limit);

        /** One page of the naturalist's sightings, newest first. */
        Page<Sighting> forNaturalist(NaturalistName observedBy, PageRequest request);

        /**
         * The naturalist's own sighting, or empty when no sighting has the id or it is another naturalist's: one
         * answer for both, so a caller learns nothing about which ids exist or who owns them.
         */
        Optional<Sighting> forNaturalistAndId(NaturalistName observedBy, SightingId id);

        /**
         * The naturalist's own sightings among the given ids, in one read. An id that is missing and one that is
         * another naturalist's are left out alike.
         */
        List<Sighting> forNaturalistAndIds(NaturalistName observedBy, Set<SightingId> ids);

        /** The naturalist's sightings in which any of the subjects took part, in one repository read. */
        SightingCollection forNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects);

        /** One page of the naturalist's own sightings in which the participant took part, newest first, then by id. */
        Page<Sighting> forNaturalistAndParticipant(NaturalistName observedBy, EntityRef participant, PageRequest request);

        /**
         * The distinct references of the domain that take part in any of the naturalist's sightings, in one read; the
         * naturalist's journal bounds it.
         */
        Set<EntityRef> participantsOf(NaturalistName observedBy, DomainId domain);

        /**
         * What the naturalist has seen in the zone, from their own sightings there only: each participant and each pair
         * seen interacting, with their counts. A zone with none answers empty lists. One grouped read per table.
         */
        ZoneSightings inZone(NaturalistName observedBy, ZoneId zone);

        /**
         * One page of the naturalist's own sightings in the zone with an interaction between the two references, in
         * either direction and given in either order, newest first, then by id.
         */
        Page<Sighting> inZoneForPair(NaturalistName observedBy, ZoneId zone, EntityRef first, EntityRef second,
                                     PageRequest request);
    }

    /**
     * Reads whole {@link Stakeout} aggregates: each answer is assembled from one read of the roots and one batched read
     * of their finds. A stakeout is not a {@link com.naturalist.ddd.Named} entity, so this is not an
     * {@link EntityQuery}; every read is scoped to its owner.
     */
    interface StakeoutQuery {

        /**
         * Up to {@code limit} of the naturalist's stakeouts after {@code cursor} in the journal's newest-first order, or from
         * the newest when the cursor is null: the read behind one page of the whole journal.
         */
        List<Stakeout> olderThan(NaturalistName observedBy, @Nullable JournalCursor cursor, Integer limit);

        /** One page of the naturalist's stakeouts, newest first. */
        Page<Stakeout> forNaturalist(NaturalistName observedBy, PageRequest request);

        /** The naturalist's own stakeout, or empty when no stakeout has the id or it is another naturalist's. */
        Optional<Stakeout> forNaturalistAndId(NaturalistName observedBy, StakeoutId id);

        /**
         * The naturalist's own stakeouts among the given ids, in one read. An id that is missing and one that is
         * another naturalist's are left out alike.
         */
        List<Stakeout> forNaturalistAndIds(NaturalistName observedBy, Set<StakeoutId> ids);

        /** The naturalist's stakeouts whose target or finds include any of the subjects, in one read. */
        StakeoutCollection forNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects);
    }

    interface StoryQuery extends EntityQuery<StoryId, Story, StoryCollection> {

        /**
         * Up to {@code limit} of the naturalist's stories after {@code cursor} in the journal's newest-first order, or from
         * the newest when the cursor is null: the read behind one page of the whole journal.
         */
        List<Story> olderThan(NaturalistName writtenBy, @Nullable JournalCursor cursor, Integer limit);

        /** One page of the naturalist's stories, newest first. */
        Page<Story> forNaturalist(NaturalistName writtenBy, PageRequest request);

        /** The naturalist's own story, or empty when no story has the id or it is another naturalist's. */
        Optional<Story> forNaturalistAndId(NaturalistName writtenBy, StoryId id);

        /** The stories that link the sighting. */
        StoryCollection forSighting(SightingId sighting);

        /** The stories that link the stakeout. */
        StoryCollection forStakeout(StakeoutId stakeout);
    }

    interface SightingPhotoQuery extends EntityQuery<SightingPhotoId, SightingPhoto, SightingPhotoCollection> {

        /** The photos of any of the sightings, in one repository read. */
        SightingPhotoCollection forSightings(Set<SightingId> sightings);
    }
}
