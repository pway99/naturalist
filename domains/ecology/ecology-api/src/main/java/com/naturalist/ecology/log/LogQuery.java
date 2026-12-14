package com.naturalist.ecology.log;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.EntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.WatchId;
import com.naturalist.ecology.log.LogEntityCollections.SightingCollection;
import com.naturalist.ecology.log.LogEntityCollections.SightingPhotoCollection;
import com.naturalist.ecology.log.LogEntityCollections.StoryCollection;
import com.naturalist.ecology.log.LogEntityCollections.WatchCollection;
import com.naturalist.naturalist.NaturalistName;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Namespace query for the log sub-context — the single entry point for reading a naturalist's sightings,
 * watches, stories and sighting photos.
 *
 * <pre>{@code
 * logQuery.sightings().forNaturalist(naturalist, PageRequest.console(0));
 * logQuery.watches().forNaturalistAndParticipants(naturalist, Set.of(subject));
 * logQuery.photos().forSightings(sightingIds);
 * logQuery.timeline().page(naturalist, cursor, 25);
 * }</pre>
 *
 * The inherited {@code findByNameSet} and {@code findPage} read by id and are not scoped to an owner: they
 * serve the commands that load an entry to check who owns it. Every read on behalf of a signed-in naturalist
 * is one of the {@code forNaturalist...} methods.
 */
public interface LogQuery {

    SightingQuery sightings();

    WatchQuery watches();

    StoryQuery stories();

    SightingPhotoQuery photos();

    TimelineQuery timeline();

    /** The whole log, all three kinds in one newest-first list: what {@code /log} pages through. */
    interface TimelineQuery {

        /**
         * One page of the naturalist's log after {@code cursor} (from the newest when it is null): at most
         * {@code size} sightings, watches and stories merged newest first, from one read of each kind. An entry that
         * is not well formed is left out, counted at WARN. The answer's {@code older} is the position of the page's
         * last entry when a kept entry lies beyond the page, and null on the last page.
         *
         * @param size how many entries a page holds, 1 to {@link LogTimeline#MAX_SIZE}
         */
        LogTimeline page(NaturalistName owner, @Nullable LogCursor cursor, Integer size);
    }

    interface SightingQuery extends EntityQuery<SightingId, Sighting, SightingCollection> {

        /**
         * Up to {@code limit} of the naturalist's sightings after {@code cursor} in the log's newest-first order, or from
         * the newest when the cursor is null: the read behind one page of the whole log.
         */
        List<Sighting> olderThan(NaturalistName observedBy, @Nullable LogCursor cursor, Integer limit);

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
    }

    interface WatchQuery extends EntityQuery<WatchId, Watch, WatchCollection> {

        /**
         * Up to {@code limit} of the naturalist's watches after {@code cursor} in the log's newest-first order, or from
         * the newest when the cursor is null: the read behind one page of the whole log.
         */
        List<Watch> olderThan(NaturalistName observedBy, @Nullable LogCursor cursor, Integer limit);

        /** One page of the naturalist's watches, newest first. */
        Page<Watch> forNaturalist(NaturalistName observedBy, PageRequest request);

        /** The naturalist's own watch, or empty when no watch has the id or it is another naturalist's. */
        Optional<Watch> forNaturalistAndId(NaturalistName observedBy, WatchId id);

        /**
         * The naturalist's own watches among the given ids, in one read. An id that is missing and one that is
         * another naturalist's are left out alike.
         */
        List<Watch> forNaturalistAndIds(NaturalistName observedBy, Set<WatchId> ids);

        /** The naturalist's watches whose target or finds include any of the subjects, in one read. */
        WatchCollection forNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects);
    }

    interface StoryQuery extends EntityQuery<StoryId, Story, StoryCollection> {

        /**
         * Up to {@code limit} of the naturalist's stories after {@code cursor} in the log's newest-first order, or from
         * the newest when the cursor is null: the read behind one page of the whole log.
         */
        List<Story> olderThan(NaturalistName writtenBy, @Nullable LogCursor cursor, Integer limit);

        /** One page of the naturalist's stories, newest first. */
        Page<Story> forNaturalist(NaturalistName writtenBy, PageRequest request);

        /** The naturalist's own story, or empty when no story has the id or it is another naturalist's. */
        Optional<Story> forNaturalistAndId(NaturalistName writtenBy, StoryId id);

        /** The stories that link the sighting. */
        StoryCollection forSighting(SightingId sighting);

        /** The stories that link the watch. */
        StoryCollection forWatch(WatchId watch);
    }

    interface SightingPhotoQuery extends EntityQuery<SightingPhotoId, SightingPhoto, SightingPhotoCollection> {

        /** The photos of any of the sightings, in one repository read. */
        SightingPhotoCollection forSightings(Set<SightingId> sightings);
    }
}
