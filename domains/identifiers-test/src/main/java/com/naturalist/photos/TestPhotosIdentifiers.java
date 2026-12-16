package com.naturalist.photos;

import java.util.UUID;

/**
 * Hardcoded identifier constants for deterministic photos repository test authoring. The ids match
 * {@code photos/photos.json} exactly: Patrick's private photo, Delia's private photo, a public catalogue photo with no
 * owner and Patrick's shared (public) photo; {@code NotFound} appears in no catalog.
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

        /** A public catalogue photo of a pipevine swallowtail, with no owner. */
        public static final class CataloguePipevine {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0003-7000-8000-000000000003"));
        }

        /** Patrick's photo of a bee, which he has shared: public. */
        public static final class PatricksSharedBee {
            public static final PhotoId id = PhotoId.of(UUID.fromString("019b2a00-0004-7000-8000-000000000004"));
        }
    }
}
