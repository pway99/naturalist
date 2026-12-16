package com.naturalist.ecology.journal;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.EntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutFindId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.zone.ZoneId;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * Namespace for the journal sub-context's repositories (ADR-020). A {@code class}, so the nested contracts stay
 * {@code protected}; cross-domain access goes through the public {@link JournalQuery}.
 *
 * <ul>
 *   <li>{@link SightingRepository} — {@link Sighting} entities.</li>
 *   <li>{@link StakeoutInfoRepository} — {@link StakeoutInfo} entities, the roots of the {@link Stakeout} aggregates.</li>
 *   <li>{@link StakeoutFindRepository} — {@link StakeoutFind} entities, their finds.</li>
 *   <li>{@link StoryRepository} — {@link Story} entities.</li>
 *   <li>{@link SightingPhotoRepository} — {@link SightingPhoto} entities, each with the participants of its sighting it shows; that they are participants is the photo command's check.</li>
 * </ul>
 *
 * Every read of a naturalist's entries is scoped to that naturalist: the journal is private to its owner.
 */
class JournalRepository {

    private JournalRepository() {
    }

    protected interface SightingRepository extends EntityRepository<SightingId, Sighting> {

        /**
         * Up to {@code limit} of the naturalist's sightings strictly after {@code cursor} in the journal's newest-first order
         * (the whole journal's, so ties between kinds break by id), or from the newest when the cursor is null.
         */
        List<Sighting> getByNaturalistOlderThan(NaturalistName observedBy, @Nullable JournalCursor cursor, Integer limit);

        /** One page of a naturalist's sightings, newest first. */
        Page<Sighting> getByNaturalist(NaturalistName observedBy, PageRequest request);

        /** A naturalist's sightings in which any of the given subjects took part, in one read. */
        List<Sighting> getByNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects);

        /** The naturalist's own sightings among the given ids, in one read; an id that is missing or another's is left out. */
        List<Sighting> getByNaturalistAndIds(NaturalistName observedBy, Set<SightingId> ids);

        /** One page of the naturalist's sightings in which the participant took part, newest first, then by id. */
        Page<Sighting> forNaturalistAndParticipant(NaturalistName observedBy, EntityRef participant, PageRequest request);

        /** The distinct references of the domain that take part in any of the naturalist's sightings, in one read. */
        Set<EntityRef> participantsOf(NaturalistName observedBy, DomainId domain);

        /**
         * What the naturalist has seen in the zone, from their own sightings there only: each participant and each pair
         * seen interacting, with their counts ({@link ZoneSightings#fold}). A zone with none answers empty lists.
         */
        ZoneSightings summaryOfZone(NaturalistName observedBy, ZoneId zone);

        /**
         * One page of the naturalist's sightings in the zone with an interaction between the two references, in either
         * direction and given in either order, newest first, then by id.
         */
        Page<Sighting> getByNaturalistZoneAndPair(NaturalistName observedBy, ZoneId zone, EntityRef first,
                                                  EntityRef second, PageRequest request);

        /** Removes the sighting; an unknown id is a no-op. Refused while a photo still belongs to it. */
        void delete(SightingId id);
    }

    /** The roots of the {@link Stakeout} aggregates; their finds are the {@link StakeoutFindRepository}'s. */
    protected interface StakeoutInfoRepository extends EntityRepository<StakeoutId, StakeoutInfo> {

        /**
         * Up to {@code limit} of the naturalist's stakeouts strictly after {@code cursor} in the journal's newest-first order
         * (the whole journal's, so ties between kinds break by id), or from the newest when the cursor is null.
         */
        List<StakeoutInfo> getByNaturalistOlderThan(NaturalistName observedBy, @Nullable JournalCursor cursor, Integer limit);

        /** One page of a naturalist's stakeouts, newest first. */
        Page<StakeoutInfo> getByNaturalist(NaturalistName observedBy, PageRequest request);

        /** A naturalist's stakeouts whose target, or any of whose finds, is one of the given subjects, in one read. */
        List<StakeoutInfo> getByNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects);

        /** The naturalist's own stakeouts among the given ids, in one read; an id that is missing or another's is left out. */
        List<StakeoutInfo> getByNaturalistAndIds(NaturalistName observedBy, Set<StakeoutId> ids);

        /**
         * Removes the stakeout; an unknown id is a no-op. Refused while a find still belongs to it. A story that links
         * it loses the link.
         */
        void delete(StakeoutId id);
    }

    /** The finds of the {@link Stakeout} aggregates, each keyed to its stakeout. */
    protected interface StakeoutFindRepository extends EntityRepository<StakeoutFindId, StakeoutFind> {

        /** The finds of any of the given stakeouts, in one read, in the order they were recorded. */
        List<StakeoutFind> getByStakeouts(Set<StakeoutId> stakeouts);

        /** Removes every find of the stakeout, in one statement; a stakeout with none is a no-op. */
        void deleteByStakeout(StakeoutId stakeout);
    }

    protected interface StoryRepository extends EntityRepository<StoryId, Story> {

        /**
         * Up to {@code limit} of the naturalist's stories strictly after {@code cursor} in the journal's newest-first order
         * (the whole journal's, so ties between kinds break by id), or from the newest when the cursor is null.
         */
        List<Story> getByNaturalistOlderThan(NaturalistName writtenBy, @Nullable JournalCursor cursor, Integer limit);

        /** One page of a naturalist's stories, newest first. */
        Page<Story> getByNaturalist(NaturalistName writtenBy, PageRequest request);

        /** The stories that link the sighting. */
        List<Story> getBySighting(SightingId sighting);

        /** The stories that link the stakeout. */
        List<Story> getByStakeout(StakeoutId stakeout);

        /** Removes the story; an unknown id is a no-op. */
        void delete(StoryId id);
    }

    protected interface SightingPhotoRepository extends EntityRepository<SightingPhotoId, SightingPhoto> {

        /** The photos of any of the given sightings, in one read. */
        List<SightingPhoto> getBySightings(Set<SightingId> sightings);

        /**
         * One page of the photos whose share has {@code status}, across every naturalist's sightings, oldest submitted
         * first, then by id: the review queue's read. A photo with no share is never among them.
         */
        Page<SightingPhoto> getByShareStatus(ShareStatus status, PageRequest request);

        /** Removes the photo row; an unknown id is a no-op. */
        void delete(SightingPhotoId id);

        /** Removes every photo row of the sighting, in one statement; a sighting with none is a no-op. */
        void deleteBySighting(SightingId sighting);
    }
}
