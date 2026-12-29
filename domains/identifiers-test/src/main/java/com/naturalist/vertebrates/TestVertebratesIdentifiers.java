package com.naturalist.vertebrates;

import java.util.UUID;

/**
 * Hardcoded identifier constants for deterministic vertebrates repository test authoring.
 * <p>
 * Each rank names real catalogued records, birds and reptiles both, and a {@code NotFound} holder whose names are
 * guaranteed absent from the JSON catalog.
 */
public class TestVertebratesIdentifiers {

    private TestVertebratesIdentifiers() {
    }

    public static class VertebrateOrders {

        private VertebrateOrders() {
        }

        public static class NotFound {
            public static final VertebrateOrderName name = VertebrateOrderName.of("unobtainium-ales");
        }

        /** The perching birds: the order with the most catalogued families, the order to family rollup case. */
        public static class Passeriformes {
            public static final VertebrateOrderName name = VertebrateOrderName.of("passeriformes");
        }

        public static class Piciformes {
            public static final VertebrateOrderName name = VertebrateOrderName.of("piciformes");
        }

        /** The lizards and snakes: one order, told apart by the clade their families are placed in. */
        public static class Squamata {
            public static final VertebrateOrderName name = VertebrateOrderName.of("squamata");
        }

        public static class Testudines {
            public static final VertebrateOrderName name = VertebrateOrderName.of("testudines");
        }
    }

    public static class VertebrateFamilies {

        private VertebrateFamilies() {
        }

        public static class NotFound {
            public static final VertebrateFamilyName name = VertebrateFamilyName.of("unobtainium-idae");
        }

        /** Two catalogued genera: the family to genera rollup case. */
        public static class Corvidae {
            public static final VertebrateFamilyName name = VertebrateFamilyName.of("corvidae");
        }

        public static class Picidae {
            public static final VertebrateFamilyName name = VertebrateFamilyName.of("picidae");
        }

        public static class Phrynosomatidae {
            public static final VertebrateFamilyName name = VertebrateFamilyName.of("phrynosomatidae");
        }

        /** Four catalogued snake genera. */
        public static class Colubridae {
            public static final VertebrateFamilyName name = VertebrateFamilyName.of("colubridae");
        }

        /** The pit vipers: the family whose venom its genera and species inherit. */
        public static class Viperidae {
            public static final VertebrateFamilyName name = VertebrateFamilyName.of("viperidae");
        }
    }

    public static class VertebrateGenera {

        private VertebrateGenera() {
        }

        public static class NotFound {
            public static final VertebrateGenusName name = VertebrateGenusName.of("unobtainium-genus");
        }

        public static class Aphelocoma {
            public static final VertebrateGenusName name = VertebrateGenusName.of("aphelocoma");
        }

        public static class Melanerpes {
            public static final VertebrateGenusName name = VertebrateGenusName.of("melanerpes");
        }

        public static class Sceloporus {
            public static final VertebrateGenusName name = VertebrateGenusName.of("sceloporus");
        }

        public static class Crotalus {
            public static final VertebrateGenusName name = VertebrateGenusName.of("crotalus");
        }
    }

    public static class Species {

        private Species() {
        }

        public static class NotFound {
            public static final VertebrateSpeciesName name = VertebrateSpeciesName.of("unobtainium-genus-fictus");
        }

        public static class AphelocomaCalifornica {
            public static final VertebrateSpeciesName name = VertebrateSpeciesName.of("aphelocoma-californica");
        }

        public static class MelanerpesFormicivorus {
            public static final VertebrateSpeciesName name = VertebrateSpeciesName.of("melanerpes-formicivorus");
        }

        public static class SceloporusOccidentalis {
            public static final VertebrateSpeciesName name = VertebrateSpeciesName.of("sceloporus-occidentalis");
        }

        public static class CrotalusOreganus {
            public static final VertebrateSpeciesName name = VertebrateSpeciesName.of("crotalus-oreganus");
        }

        /** The killdeer, whose chicks run soon after they hatch. */
        public static class CharadriusVociferus {
            public static final VertebrateSpeciesName name = VertebrateSpeciesName.of("charadrius-vociferus");
        }
    }

    /**
     * Sightings and photos the tests insert as they run. The catalogue has none of its own yet, and inventing one would
     * put a false sighting on the public site, so these never appear in a seed file.
     */
    public static class TestOnly {

        private TestOnly() {
        }

        public static final VertebrateObservationId observation =
                VertebrateObservationId.of(UUID.fromString("026ee000-0000-7000-8000-000000000011"));
        public static final VertebrateObservationId secondObservation =
                VertebrateObservationId.of(UUID.fromString("026ee000-0000-7000-8000-000000000012"));
        public static final VertebrateObservationId absentObservation =
                VertebrateObservationId.of(UUID.fromString("026ee000-0000-7000-8000-000000000013"));
        public static final VertebrateImageId image =
                VertebrateImageId.of(UUID.fromString("026ee000-0000-7000-8000-000000000021"));
        public static final VertebrateImageId secondImage =
                VertebrateImageId.of(UUID.fromString("026ee000-0000-7000-8000-000000000022"));
        public static final VertebrateImageId absentImage =
                VertebrateImageId.of(UUID.fromString("026ee000-0000-7000-8000-000000000023"));
    }
}
