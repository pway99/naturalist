package com.naturalist.photos;

import java.util.UUID;

/**
 * Hardcoded identifier constants for deterministic photos repository test authoring. The ids match
 * {@code photos/photos.json} exactly: Patrick's private photo, Delia's private photo, a public catalogue photo with no
 * owner and Patrick's shared (public) photo, then the photos the ecology journal's sighting photos and the zone
 * galleries refer to ({@code sighting-photos.json}, {@code zone-photos.json}), all Patrick's: the journal's private,
 * the shared zones' public; then the organism catalogue photos the insects, plants and arachnids images refer to
 * (no owner, public), of which {@link Photo.CataloguePipevine} is the insects pipevine image's;
 * {@code NotFound} appears in no catalog.
 */
public final class TestPhotosIdentifiers {

    private TestPhotosIdentifiers() {
    }

    public static final class Photo {

        private Photo() {
        }

        /** Fictitious identifier for the {@code Photo} scope — guaranteed absent from any catalog. */
        public static final class NotFound {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0009-7000-8000-000000000009"));
        }

        /** Patrick's private photo of a swallowtail in the back yard. */
        public static final class PatricksSwallowtail {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0001-7000-8000-000000000001"));
        }

        /** Delia's private photo of her pond. */
        public static final class DeliasPond {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0002-7000-8000-000000000002"));
        }

        /** A public catalogue photo of a pipevine swallowtail, with no owner: the insects battus-philenor image's photo. */
        public static final class CataloguePipevine {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0003-7000-8000-000000000003"));
        }

        /** Patrick's photo of a bee, which he has shared: public. */
        public static final class PatricksSharedBee {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0004-7000-8000-000000000004"));
        }

        /** The first photo of Patrick's pipevine larvae sighting (the journal's), private. */
        public static final class PipevineLarvaeFirst {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0011-7000-8000-000000000011"));
        }

        /** The second photo of Patrick's pipevine larvae sighting, private. */
        public static final class PipevineLarvaeSecond {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0012-7000-8000-000000000012"));
        }

        /** The first photo of Patrick's egg-laying sighting, private. */
        public static final class EggLayingThird {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0013-7000-8000-000000000013"));
        }

        /** The second photo of Patrick's egg-laying sighting, private. */
        public static final class EggLayingFourth {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0014-7000-8000-000000000014"));
        }

        /** Patrick's April photo in his Backyard zone's gallery, public (the zone is shared with everyone). */
        public static final class BackyardApril {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0021-7000-8000-000000000021"));
        }

        /** Patrick's May morning photo in his Backyard zone's gallery, public (the zone is shared with everyone). */
        public static final class BackyardMayMorning {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0022-7000-8000-000000000022"));
        }

        /** Patrick's May evening photo in his Backyard zone's gallery, public (the zone is shared with everyone). */
        public static final class BackyardMayEvening {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0023-7000-8000-000000000023"));
        }

        /** Patrick's May photo in his Box 1 zone's gallery, public (the zone is shared with everyone). */
        public static final class BoxOneMay {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0024-7000-8000-000000000024"));
        }
    }
}
