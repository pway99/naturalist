package com.naturalist.ecology;

import com.naturalist.naturalist.NaturalistName;

import java.util.UUID;

/**
 * Hardcoded {@code EntityId} constants for deterministic ecology repository test authoring. The ids match the
 * fixture JSON exactly. A {@code SightingPhoto} belongs to its sighting and a {@code StakeoutFind} to its stakeout, so
 * each nests inside its parent; {@code NotFound} holds one fictitious id per entity type and appears in no catalog.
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
        public static final StakeoutId stakeout =
                StakeoutId.of(UUID.fromString("026ec000-ffff-7000-8000-ec020000ffff"));
        public static final StoryId story =
                StoryId.of(UUID.fromString("026ec000-ffff-7000-8000-ec030000ffff"));
        public static final SightingPhotoId photo =
                SightingPhotoId.of(UUID.fromString("026ec000-ffff-7000-8000-ec040000ffff"));
        public static final StakeoutFindId find =
                StakeoutFindId.of(UUID.fromString("026ec000-ffff-7000-8000-ec050000ffff"));
        public static final PendingIdentificationId pending =
                PendingIdentificationId.of(UUID.fromString("026ec000-ffff-7000-8000-ec060000ffff"));
    }

    /** Identification requests: Patrick's three (waiting, not kept, failed) and Delia's one, waiting. */
    public static final class PendingIdentifications {

        private PendingIdentifications() {
        }

        /** Patrick, submitted 2026-04-07 10:00, claimed 10:01 (a worker holds it). */
        public static final class Waiting {
            public static final PendingIdentificationId id =
                    PendingIdentificationId.of(UUID.fromString("026ec000-0001-7000-8000-ec0600000001"));
        }

        /** Patrick, submitted 2026-04-08 09:00: the model found no receiver; the photo is kept. */
        public static final class NotKept {
            public static final PendingIdentificationId id =
                    PendingIdentificationId.of(UUID.fromString("026ec000-0002-7000-8000-ec0600000002"));
        }

        /** Patrick, submitted 2026-04-09 08:00: the vision call timed out. */
        public static final class Failed {
            public static final PendingIdentificationId id =
                    PendingIdentificationId.of(UUID.fromString("026ec000-0003-7000-8000-ec0600000003"));
        }

        /** Delia, submitted 2026-04-07 11:00, not yet claimed. */
        public static final class DeliaWaiting {
            public static final PendingIdentificationId id =
                    PendingIdentificationId.of(UUID.fromString("026ec000-0004-7000-8000-ec0600000004"));
        }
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

        /** Patrick, 2026-03-10, Box 1: honey bees taking nectar from the borage. No photos. */
        public static final class BoxNectar {
            public static final SightingId id =
                    SightingId.of(UUID.fromString("026ec000-0005-7000-8000-ec0100000005"));
        }

        /**
         * Patrick, 2026-03-17, Box 1: the borage visiting the honey bee (the pair recorded the other way round) and the
         * bee taking pollen from it, in one sighting. No photos.
         */
        public static final class BoxVisitAndPollen {
            public static final SightingId id =
                    SightingId.of(UUID.fromString("026ec000-0006-7000-8000-ec0100000006"));
        }

        /** Patrick, 2026-03-24, Box 1: a pipevine swallowtail alone, no interaction. No photos. */
        public static final class BoxSwallowtail {
            public static final SightingId id =
                    SightingId.of(UUID.fromString("026ec000-0007-7000-8000-ec0100000007"));
        }

        /** Delia, 2026-03-20, in Patrick's shared Box 1: a honey bee taking nectar from the borage. No photos. */
        public static final class DeliaBoxNectar {
            public static final SightingId id =
                    SightingId.of(UUID.fromString("026ec000-0008-7000-8000-ec0100000008"));
        }
    }

    public static final class Stakeouts {

        private Stakeouts() {
        }

        /** Patrick, 2026-04-06: ten minutes at the borage; honey bees came. */
        public static final class BorageBees {
            public static final StakeoutId id =
                    StakeoutId.of(UUID.fromString("026ec000-0001-7000-8000-ec0200000001"));

            public static final class Finds {

                private Finds() {
                }

                /** Four honey bees taking nectar from the borage. */
                public static final class HoneyBees {
                    public static final StakeoutFindId id =
                            StakeoutFindId.of(UUID.fromString("026ec000-0001-7000-8000-ec0500000001"));
                }
            }
        }

        /** Patrick, 2026-04-07: fifteen minutes at the pipevine; nothing came, which is data. */
        public static final class PipevineEmpty {
            public static final StakeoutId id =
                    StakeoutId.of(UUID.fromString("026ec000-0002-7000-8000-ec0200000002"));
        }

        /** Patrick, 2026-04-09: twenty minutes at the pipevine; a swallowtail laid eggs. */
        public static final class PipevineEggs {
            public static final StakeoutId id =
                    StakeoutId.of(UUID.fromString("026ec000-0003-7000-8000-ec0200000003"));

            public static final class Finds {

                private Finds() {
                }

                /** Two pipevine swallowtails laying eggs on the pipevine. */
                public static final class Swallowtail {
                    public static final StakeoutFindId id =
                            StakeoutFindId.of(UUID.fromString("026ec000-0002-7000-8000-ec0500000002"));
                }
            }
        }

        /** Delia, 2026-05-02: ten minutes at the borage with the school group; honey bees came. */
        public static final class SchoolBorage {
            public static final StakeoutId id =
                    StakeoutId.of(UUID.fromString("026ec000-0004-7000-8000-ec0200000004"));

            public static final class Finds {

                private Finds() {
                }

                /** Two honey bees visiting the borage. */
                public static final class HoneyBees {
                    public static final StakeoutFindId id =
                            StakeoutFindId.of(UUID.fromString("026ec000-0003-7000-8000-ec0500000003"));
                }

                /** One honey bee gathering pollen from the borage. */
                public static final class HoneyBeePollen {
                    public static final StakeoutFindId id =
                            StakeoutFindId.of(UUID.fromString("026ec000-0004-7000-8000-ec0500000004"));
                }
            }
        }
    }

    public static final class Stories {

        private Stories() {
        }

        /** Patrick, 2026-04-10, newer: the borage afternoon (a sighting and two stakeouts). */
        public static final class BorageAfternoon {
            public static final StoryId id =
                    StoryId.of(UUID.fromString("026ec000-0001-7000-8000-ec0300000001"));
        }

        /** Patrick, 2026-04-09, older: the pipevine week (two sightings and a stakeout). */
        public static final class PipevineWeek {
            public static final StoryId id =
                    StoryId.of(UUID.fromString("026ec000-0002-7000-8000-ec0300000002"));
        }

        /** Delia, 2026-05-02: the school visit (a sighting and a stakeout). */
        public static final class SchoolVisit {
            public static final StoryId id =
                    StoryId.of(UUID.fromString("026ec000-0003-7000-8000-ec0300000003"));
        }
    }
}
