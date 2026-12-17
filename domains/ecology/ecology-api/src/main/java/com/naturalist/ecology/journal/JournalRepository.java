package com.naturalist.ecology.journal;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.EntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutFindId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.zone.ZoneId;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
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
 *   <li>{@link PendingIdentificationRepository} — {@link PendingIdentification} entities, a naturalist's identification requests still to settle.</li>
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

    protected interface PendingIdentificationRepository extends EntityRepository<PendingIdentificationId, PendingIdentification> {

        /** One page of the naturalist's requests, newest submitted first, then by id. */
        Page<PendingIdentification> forNaturalist(NaturalistName naturalist, PageRequest request);

        /** How many of the naturalist's requests are {@code WAITING}. */
        Integer countWaiting(NaturalistName naturalist);

        /**
         * Claims the request for a worker, atomically: sets {@code attemptedAt} to {@code now} and answers true only
         * when the request is {@code WAITING} and either unclaimed or last claimed before {@code staleBefore}. Any
         * other request, a settled or unknown one included, answers false and is left as it was.
         */
        boolean claim(PendingIdentificationId id, Instant now, Instant staleBefore);

        /** Gives a claim back: clears {@code attemptedAt} of the request, if it is {@code WAITING}; otherwise a no-op. */
        void releaseClaim(PendingIdentificationId id);

        /**
         * Writes the worker's answer over the request, atomically, only while the stored request is still
         * {@code WAITING}: answers true when it was written, false when the request is gone (discarded while the model
         * worked) or already settled, which are left as they are.
         */
        boolean settle(PendingIdentification settled);

        /**
         * Deletes the request, atomically, only while it is still {@code WAITING}: answers true when it was deleted, false
         * when it is gone or settled, which are left as they are. A kept answer's transaction starts with it, so a request
         * discarded while the model worked never becomes a sighting.
         */
        boolean deleteWaiting(PendingIdentificationId id);

        /**
         * Writes a settled request again as a new submit, atomically, only while the stored request is not
         * {@code WAITING}: answers true when it was written, false when it is gone or already waiting again (a retry
         * that won the race), which are left as they are.
         */
        boolean resubmit(PendingIdentification request);

        /**
         * Deletes the request, atomically, only while it is settled (not {@code WAITING}): answers true when it was
         * deleted, false when it is gone or waiting again (retried since it was read), which are left as they are.
         */
        boolean deleteSettled(PendingIdentificationId id);

        /**
         * One page of the {@code WAITING} requests a worker may claim now (unclaimed, or last claimed before
         * {@code staleBefore}), oldest submitted first, then by id, across every naturalist.
         */
        Page<PendingIdentification> claimable(Instant staleBefore, PageRequest request);

        /**
         * One page of the settled ({@code NOT_KEPT} or {@code FAILED}) requests submitted strictly before {@code before},
         * oldest first, then by id, across every naturalist: the clean-up's read.
         */
        Page<PendingIdentification> settledBefore(Instant before, PageRequest request);

        /** Removes the request; an unknown id is a no-op. */
        void delete(PendingIdentificationId id);
    }
}
