package com.naturalist.ecology;

import com.naturalist.naturalist.NaturalistName;

import java.util.UUID;

/**
 * Hardcoded {@code EntityId} constants for deterministic ecology repository test authoring. The ids match the
 * fixture JSON exactly. A {@code SightingPhoto} belongs to its sighting, so photos nest inside the sighting they
 * are attached to; {@code NotFound} holds one fictitious id per entity type and appears in no catalog.
 */
public final class TestEcologyIdentifiers {

    private TestEcologyIdentifiers() {
    }

    /** The two test naturalists who own the fixture entries. */
    public static final class Naturalists {

        private Naturalists() {
        }

        public static final class Patrick {
            public static final NaturalistName name = NaturalistName.of("patrick-way");
        }

        public static final class Delia {
            public static final NaturalistName name = NaturalistName.of("delia-durrell");
        }

        /** Fictitious naturalist who owns no entry. */
        public static final class NotFound {
            public static final NaturalistName name = NaturalistName.of("unobtainium-naturalist");
        }
    }

    /** Fictitious identifiers, guaranteed absent from any catalog. */
    public static final class NotFound {

        private NotFound() {
        }

        public static final SightingId sighting =
                SightingId.of(UUID.fromString("026ec000-ffff-7000-8000-ec010000ffff"));
        public static final WatchId watch =
                WatchId.of(UUID.fromString("026ec000-ffff-7000-8000-ec020000ffff"));
        public static final StoryId story =
                StoryId.of(UUID.fromString("026ec000-ffff-7000-8000-ec030000ffff"));
        public static final SightingPhotoId photo =
                SightingPhotoId.of(UUID.fromString("026ec000-ffff-7000-8000-ec040000ffff"));
    }

    public static final class Sightings {

        private Sightings() {
        }

        /** Patrick, 2026-04-04: pipevine swallowtail larvae eating the California pipevine. Has two photos. */
        public static final class PipevineLarvae {
            public static final SightingId id =
                    SightingId.of(UUID.fromString("026ec000-0001-7000-8000-ec0100000001"));

            public static final class Photos {

                private Photos() {
                }

                public static final class First {
                    public static final SightingPhotoId id =
                            SightingPhotoId.of(UUID.fromString("026ec000-0001-7000-8000-ec0400000001"));
                }

                public static final class Second {
                    public static final SightingPhotoId id =
                            SightingPhotoId.of(UUID.fromString("026ec000-0002-7000-8000-ec0400000002"));
                }
            }
        }

        /** Patrick, 2026-04-06T20:30Z: honey bees on borage in the backyard, half an hour after the sensor peak. */
        public static final class BeeOnBorage {
            public static final SightingId id =
                    SightingId.of(UUID.fromString("026ec000-0002-7000-8000-ec0100000002"));
        }

        /** Patrick, 2026-04-09: an adult pipevine swallowtail laying eggs on the pipevine. Has two photos. */
        public static final class EggLaying {
            public static final SightingId id =
                    SightingId.of(UUID.fromString("026ec000-0003-7000-8000-ec0100000003"));

            public static final class Photos {

                private Photos() {
                }

                public static final class Third {
                    public static final SightingPhotoId id =
                            SightingPhotoId.of(UUID.fromString("026ec000-0003-7000-8000-ec0400000003"));
                }

                public static final class Fourth {
                    public static final SightingPhotoId id =
                            SightingPhotoId.of(UUID.fromString("026ec000-0004-7000-8000-ec0400000004"));
                }
            }
        }

        /** Delia, 2026-05-02: a honey bee visiting borage, shown to the school group. No photos. */
        public static final class SchoolVisitBee {
            public static final SightingId id =
                    SightingId.of(UUID.fromString("026ec000-0004-7000-8000-ec0100000004"));
        }
    }

    public static final class Watches {

        private Watches() {
        }

        /** Patrick, 2026-04-06: ten minutes at the borage; honey bees came. */
        public static final class BorageBees {
            public static final WatchId id =
                    WatchId.of(UUID.fromString("026ec000-0001-7000-8000-ec0200000001"));
        }

        /** Patrick, 2026-04-07: fifteen minutes at the pipevine; nothing came, which is data. */
        public static final class PipevineEmpty {
            public static final WatchId id =
                    WatchId.of(UUID.fromString("026ec000-0002-7000-8000-ec0200000002"));
        }

        /** Patrick, 2026-04-09: twenty minutes at the pipevine; a swallowtail laid eggs. */
        public static final class PipevineEggs {
            public static final WatchId id =
                    WatchId.of(UUID.fromString("026ec000-0003-7000-8000-ec0200000003"));
        }

        /** Delia, 2026-05-02: ten minutes at the borage with the school group; honey bees came. */
        public static final class SchoolBorage {
            public static final WatchId id =
                    WatchId.of(UUID.fromString("026ec000-0004-7000-8000-ec0200000004"));
        }
    }

    public static final class Stories {

        private Stories() {
        }

        /** Patrick, 2026-04-10, newer: the borage afternoon (a sighting and two watches). */
        public static final class BorageAfternoon {
            public static final StoryId id =
                    StoryId.of(UUID.fromString("026ec000-0001-7000-8000-ec0300000001"));
        }

        /** Patrick, 2026-04-09, older: the pipevine week (two sightings and a watch). */
        public static final class PipevineWeek {
            public static final StoryId id =
                    StoryId.of(UUID.fromString("026ec000-0002-7000-8000-ec0300000002"));
        }

        /** Delia, 2026-05-02: the school visit (a sighting and a watch). */
        public static final class SchoolVisit {
            public static final StoryId id =
                    StoryId.of(UUID.fromString("026ec000-0003-7000-8000-ec0300000003"));
        }
    }
}
