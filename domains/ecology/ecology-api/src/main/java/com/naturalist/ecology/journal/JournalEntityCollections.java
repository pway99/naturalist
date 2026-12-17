package com.naturalist.ecology.journal;

import com.naturalist.ddd.BehavioralCollection;

import java.util.Collection;
import java.util.List;

/**
 * Namespace for the journal sub-context's {@link BehavioralCollection} return types (ADR-011).
 *
 * <ul>
 *   <li>{@link SightingCollection} — multi-result return type for {@link Sighting}.</li>
 *   <li>{@link StakeoutCollection} — multi-result return type for {@link Stakeout}.</li>
 *   <li>{@link StoryCollection} — multi-result return type for {@link Story}.</li>
 *   <li>{@link SightingPhotoCollection} — multi-result return type for {@link SightingPhoto}.</li>
 *   <li>{@link PendingIdentificationCollection} — multi-result return type for {@link PendingIdentification}.</li>
 * </ul>
 */
public interface JournalEntityCollections {

    final class SightingCollection extends BehavioralCollection<Sighting> {

        SightingCollection(Collection<Sighting> sightings) {
            super(sightings);
        }

        public static SightingCollection of(Collection<Sighting> sightings) {
            return new SightingCollection(sightings);
        }

        public static SightingCollection empty() {
            return new SightingCollection(List.of());
        }
    }

    final class StakeoutCollection extends BehavioralCollection<Stakeout> {

        StakeoutCollection(Collection<Stakeout> stakeouts) {
            super(stakeouts);
        }

        public static StakeoutCollection of(Collection<Stakeout> stakeouts) {
            return new StakeoutCollection(stakeouts);
        }

        public static StakeoutCollection empty() {
            return new StakeoutCollection(List.of());
        }
    }

    final class StoryCollection extends BehavioralCollection<Story> {

        StoryCollection(Collection<Story> stories) {
            super(stories);
        }

        public static StoryCollection of(Collection<Story> stories) {
            return new StoryCollection(stories);
        }

        public static StoryCollection empty() {
            return new StoryCollection(List.of());
        }
    }

    final class SightingPhotoCollection extends BehavioralCollection<SightingPhoto> {

        SightingPhotoCollection(Collection<SightingPhoto> photos) {
            super(photos);
        }

        public static SightingPhotoCollection of(Collection<SightingPhoto> photos) {
            return new SightingPhotoCollection(photos);
        }

        public static SightingPhotoCollection empty() {
            return new SightingPhotoCollection(List.of());
        }
    }

    final class PendingIdentificationCollection extends BehavioralCollection<PendingIdentification> {

        PendingIdentificationCollection(Collection<PendingIdentification> requests) {
            super(requests);
        }

        public static PendingIdentificationCollection of(Collection<PendingIdentification> requests) {
            return new PendingIdentificationCollection(requests);
        }

        public static PendingIdentificationCollection empty() {
            return new PendingIdentificationCollection(List.of());
        }
    }
}
