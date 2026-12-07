package com.naturalist.arachnids;

import java.util.UUID;

/**
 * Hardcoded identifier constants for deterministic arachnids repository test authoring.
 * <p>
 * Each rank names its real catalogued records and a {@code NotFound} holder whose names are
 * guaranteed absent from the JSON catalog. Observations and photos are the exception: they are
 * the naturalist's own sightings, and the seed holds one of each, so the second known id that
 * set-based contract tests need comes from {@link TestOnly}: entities the tests insert during
 * per-test setup and that never appear in the seed JSON.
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

        /** The spiders — carries four catalogued families, the order→family rollup case. */
        public static class Araneae {
            public static final ArachnidOrderName name = ArachnidOrderName.of("araneae");
        }

        public static class Opiliones {
            public static final ArachnidOrderName name = ArachnidOrderName.of("opiliones");
        }

        public static class Pseudoscorpiones {
            public static final ArachnidOrderName name = ArachnidOrderName.of("pseudoscorpiones");
        }

        public static class Mesostigmata {
            public static final ArachnidOrderName name = ArachnidOrderName.of("mesostigmata");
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

        public static class Salticidae {
            public static final ArachnidFamilyName name = ArachnidFamilyName.of("salticidae");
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

        public static class Argiope {
            public static final ArachnidGenusName name = ArachnidGenusName.of("argiope");
        }

        public static class Pardosa {
            public static final ArachnidGenusName name = ArachnidGenusName.of("pardosa");
        }

        public static class Phidippus {
            public static final ArachnidGenusName name = ArachnidGenusName.of("phidippus");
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

        public static class ArgiopeAurantia {
            public static final ArachnidSpeciesName name = ArachnidSpeciesName.of("argiope-aurantia");
        }

        public static class PardosaMilvina {
            public static final ArachnidSpeciesName name = ArachnidSpeciesName.of("pardosa-milvina");
        }

        public static class PhidippusAudax {
            public static final ArachnidSpeciesName name = ArachnidSpeciesName.of("phidippus-audax");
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
     * Second entities that exist only inside a test: the seed holds one observation and one photo,
     * the naturalist's own, and the contracts need two known ids, so each test inserts one here
     * during setup. These never appear in a seed file.
     */
    public static class TestOnly {

        private TestOnly() {
        }

        public static final ArachnidObservationId observation =
                ArachnidObservationId.of(UUID.fromString("026ee000-0000-7000-8000-000000000001"));
        public static final ArachnidImageId image =
                ArachnidImageId.of(UUID.fromString("026ee000-0000-7000-8000-000000000002"));
    }
}
