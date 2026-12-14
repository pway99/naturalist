package com.naturalist.ecology.log;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.EntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.WatchId;
import com.naturalist.naturalist.NaturalistName;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * Namespace for the log sub-context's repositories (ADR-020). A {@code class}, so the nested contracts stay
 * {@code protected}; cross-domain access goes through the public {@link LogQuery}.
 *
 * <ul>
 *   <li>{@link SightingRepository} — {@link Sighting} entities.</li>
 *   <li>{@link WatchRepository} — {@link Watch} entities.</li>
 *   <li>{@link StoryRepository} — {@link Story} entities.</li>
 *   <li>{@link SightingPhotoRepository} — {@link SightingPhoto} entities.</li>
 * </ul>
 *
 * Every read of a naturalist's entries is scoped to that naturalist: the log is private to its owner.
 */
class LogRepository {

    private LogRepository() {
    }

    protected interface SightingRepository extends EntityRepository<SightingId, Sighting> {

        /**
         * Up to {@code limit} of the naturalist's sightings strictly after {@code cursor} in the log's newest-first order
         * (the whole log's, so ties between kinds break by id), or from the newest when the cursor is null.
         */
        List<Sighting> getByNaturalistOlderThan(NaturalistName observedBy, @Nullable LogCursor cursor, Integer limit);

        /** One page of a naturalist's sightings, newest first. */
        Page<Sighting> getByNaturalist(NaturalistName observedBy, PageRequest request);

        /** A naturalist's sightings in which any of the given subjects took part, in one read. */
        List<Sighting> getByNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects);

        /** The naturalist's own sightings among the given ids, in one read; an id that is missing or another's is left out. */
        List<Sighting> getByNaturalistAndIds(NaturalistName observedBy, Set<SightingId> ids);

        /** Removes the sighting; an unknown id is a no-op. Refused while a photo still belongs to it. */
        void delete(SightingId id);
    }

    protected interface WatchRepository extends EntityRepository<WatchId, Watch> {

        /**
         * Up to {@code limit} of the naturalist's watches strictly after {@code cursor} in the log's newest-first order
         * (the whole log's, so ties between kinds break by id), or from the newest when the cursor is null.
         */
        List<Watch> getByNaturalistOlderThan(NaturalistName observedBy, @Nullable LogCursor cursor, Integer limit);

        /** One page of a naturalist's watches, newest first. */
        Page<Watch> getByNaturalist(NaturalistName observedBy, PageRequest request);

        /** A naturalist's watches whose target, or any of whose finds, is one of the given subjects, in one read. */
        List<Watch> getByNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects);

        /** The naturalist's own watches among the given ids, in one read; an id that is missing or another's is left out. */
        List<Watch> getByNaturalistAndIds(NaturalistName observedBy, Set<WatchId> ids);

        /** Removes the watch; an unknown id is a no-op. */
        void delete(WatchId id);
    }

    protected interface StoryRepository extends EntityRepository<StoryId, Story> {

        /**
         * Up to {@code limit} of the naturalist's stories strictly after {@code cursor} in the log's newest-first order
         * (the whole log's, so ties between kinds break by id), or from the newest when the cursor is null.
         */
        List<Story> getByNaturalistOlderThan(NaturalistName writtenBy, @Nullable LogCursor cursor, Integer limit);

        /** One page of a naturalist's stories, newest first. */
        Page<Story> getByNaturalist(NaturalistName writtenBy, PageRequest request);

        /** The stories that link the sighting. */
        List<Story> getBySighting(SightingId sighting);

        /** The stories that link the watch. */
        List<Story> getByWatch(WatchId watch);

        /** Removes the story; an unknown id is a no-op. */
        void delete(StoryId id);
    }

    protected interface SightingPhotoRepository extends EntityRepository<SightingPhotoId, SightingPhoto> {

        /** The photos of any of the given sightings, in one read. */
        List<SightingPhoto> getBySightings(Set<SightingId> sightings);

        /** Removes the photo row; an unknown id is a no-op. */
        void delete(SightingPhotoId id);

        /** Removes every photo row of the sighting, in one statement; a sighting with none is a no-op. */
        void deleteBySighting(SightingId sighting);
    }
}
