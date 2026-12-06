package com.naturalist.arachnids;

import java.util.UUID;

/**
 * Hardcoded identifier constants for deterministic arachnids repository test authoring.
 * <p>
 * Each rank names its real catalogued records and a {@code NotFound} holder whose names are
 * guaranteed absent from the JSON catalog. Most ranks hold a single real record, so the second
 * known name that set-based contract tests need comes from {@link TestOnly}: entities the mock
 * tests insert during per-test setup and that never appear in the seed JSON.
 */
public class TestArachnidsIdentifiers {

    private TestArachnidsIdentifiers() {
    }

    public static class ArachnidOrders {

        private ArachnidOrders() {
        }

        public static class NotFound {
            public static final ArachnidOrderName name = ArachnidOrderName.of("unobtainium-ales");
        }

        /** The spiders — carries three catalogued families, the order→family rollup case. */
        public static class Araneae {
            public static final ArachnidOrderName name = ArachnidOrderName.of("araneae");
        }

    }

    public static class ArachnidFamilies {

        private ArachnidFamilies() {
        }

        public static class NotFound {
            public static final ArachnidFamilyName name = ArachnidFamilyName.of("unobtainium-idae");
        }

        public static class Thomisidae {
            public static final ArachnidFamilyName name = ArachnidFamilyName.of("thomisidae");
        }

        public static class Lycosidae {
            public static final ArachnidFamilyName name = ArachnidFamilyName.of("lycosidae");
        }

        public static class Araneidae {
            public static final ArachnidFamilyName name = ArachnidFamilyName.of("araneidae");
        }
    }

    public static class ArachnidGenera {

        private ArachnidGenera() {
        }

        public static class NotFound {
            public static final ArachnidGenusName name = ArachnidGenusName.of("unobtainium-genus");
        }

        /** Carries the green crab spider — the genus→species rollup case. */
        public static class Misumessus {
            public static final ArachnidGenusName name = ArachnidGenusName.of("misumessus");
        }
    }

    public static class Species {

        private Species() {
        }

        public static class NotFound {
            public static final ArachnidSpeciesName name = ArachnidSpeciesName.of("unobtainium-genus-fictus");
            public static final ArachnidImageId imageId =
                    ArachnidImageId.of(UUID.fromString("026dd000-0000-7000-8000-0000000000ff"));
        }

        public static class MisumessusOblongus {
            public static final ArachnidSpeciesName name = ArachnidSpeciesName.of("misumessus-oblongus");

            public static class Images {
                private Images() {
                }

                public static final ArachnidImageId GreenCrabSpider =
                        ArachnidImageId.of(UUID.fromString("019f5f92-64d7-797a-8330-562960aafb5c"));
            }
        }
    }

    public static class FieldObservations {

        private FieldObservations() {
        }

        public static class NotFound {
            public static final ArachnidObservationId id =
                    ArachnidObservationId.of(UUID.fromString("026dd000-0000-7000-8000-0000000000fe"));
        }

        /** The green crab spider found on a zinnia near the passion fruit. */
        public static final ArachnidObservationId PatrickCrabSpider =
                ArachnidObservationId.of(UUID.fromString("019f5f92-64d7-797a-832f-bf56b8556939"));
    }

    /**
     * Second entities that exist only inside a test: the seed holds one record per rank, and the
     * contracts need two known names, so each mock test inserts its rank's entity here during setup.
     * These never appear in a seed file.
     */
    public static class TestOnly {

        private TestOnly() {
        }

        public static final ArachnidOrderName order = ArachnidOrderName.of("test-only-order");
        public static final ArachnidGenusName genus = ArachnidGenusName.of("test-only-genus");
        public static final ArachnidSpeciesName species = ArachnidSpeciesName.of("test-only-species");
        public static final ArachnidObservationId observation =
                ArachnidObservationId.of(UUID.fromString("026ee000-0000-7000-8000-000000000001"));
        public static final ArachnidImageId image =
                ArachnidImageId.of(UUID.fromString("026ee000-0000-7000-8000-000000000002"));
    }
}
