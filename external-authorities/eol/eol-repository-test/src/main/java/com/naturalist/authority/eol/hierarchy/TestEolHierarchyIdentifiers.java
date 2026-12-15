package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;

/**
 * Hardcoded identifiers for the DH 3.2 seed slice. Taxon names are EOL's own taxonIDs, lowercased; page ids are
 * the hierarchy's. {@code NotFound} holds names guaranteed absent from the slice.
 */
public class TestEolHierarchyIdentifiers {

    private TestEolHierarchyIdentifiers() {
    }

    public static class Taxa {

        private Taxa() {
        }

        /** The root: no parent, page 2913056. */
        public static class Life {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000000001");
        }

        public static class Metazoa {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000541397");
        }

        /** The kingdom EOL's "Plantae" synonym points to. */
        public static class Archaeplastida {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000097815");
        }

        /** Unranked, page 3016961, landmark 2. */
        public static class Endopterygota {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000987354");
        }

        public static class Hymenoptera {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000987355");
        }

        /** Danaus, the milkweed butterfly genus: five species children in the slice. */
        public static class Danaus {
            public static final EolTaxonName name = EolTaxonName.of("eol-000001807004");
        }

        public static class ApisMellifera {
            public static final EolTaxonName name = EolTaxonName.of("eol-000001071526");
        }

        public static class StagmomantisCalifornica {
            public static final EolTaxonName name = EolTaxonName.of("eol-000002007293");
        }

        public static class DanausPlexippus {
            public static final EolTaxonName name = EolTaxonName.of("eol-000001807041");
        }

        public static class Araneae {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000890726");
        }

        /** The crab spider family, under {@link Araneae}. */
        public static class Thomisidae {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000890800");
        }

        /** The flower crab spider genus, in {@link Thomisidae}. */
        public static class Misumena {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000890801");
        }

        /** The goldenrod crab spider, a species of {@link Misumena}. */
        public static class MisumenaVatia {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000890802");
        }

        public static class QuercusAgrifolia {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000414332");
        }

        /** Its canonical name needed repair: the file says "Payer". */
        public static class Cystopteridaceae {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000508545");
        }

        /** The nothogenus, "× Pleuriditrichum"; the file's canonical name lacks the sign. */
        public static class Pleuriditrichum {
            public static final EolTaxonName name = EolTaxonName.of("eol-000003414942");
        }

        /** Accepted, with a blank eolID in the file: no page id. */
        public static class WithoutPageId {
            public static final EolTaxonName name = EolTaxonName.of("eol-000003410856");
        }

        /** A second accepted taxon with a blank eolID, a child of {@link WithoutPageId}. */
        public static class AlsoWithoutPageId {
            public static final EolTaxonName name = EolTaxonName.of("eol-000003410863");
        }

        /** Accepted, with eolID {@code new} in the file: stored as no page id. */
        public static class WithNewPageId {
            public static final EolTaxonName name = EolTaxonName.of("eol-000003317374");
        }

        /** Morus L., the mulberry genus (plants); shares its canonical name with {@link HomonymAnimal}. */
        public static class HomonymPlant {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000438417");
        }

        /** Morus Vieillot, the gannet genus (animals). */
        public static class HomonymAnimal {
            public static final EolTaxonName name = EolTaxonName.of("eol-000000690046");
        }

        public static class NotFound {
            public static final EolTaxonName name = EolTaxonName.of("eol-999999999999");
        }
    }

    public static class PageIds {

        private PageIds() {
        }

        public static final EolPageId ApisMellifera = EolPageId.of("1045608");
        public static final EolPageId Metazoa = EolPageId.of("1");
        public static final EolPageId StagmomantisCalifornica = EolPageId.of("396549");
        public static final EolPageId DanausPlexippus = EolPageId.of("2682739");
        public static final EolPageId Insecta = EolPageId.of("344");
        public static final EolPageId Arachnida = EolPageId.of("165");
        public static final EolPageId Archaeplastida = EolPageId.of("42430800");
        public static final EolPageId Araneae = EolPageId.of("166");
        public static final EolPageId Thomisidae = EolPageId.of("7955");
        public static final EolPageId Misumena = EolPageId.of("61349");
        public static final EolPageId MisumenaVatia = EolPageId.of("1253632");
        public static final EolPageId QuercusAgrifolia = EolPageId.of("1151806");
        public static final EolPageId Endopterygota = EolPageId.of("3016961");
        public static final EolPageId Life = EolPageId.of("2913056");
        public static final EolPageId NotFound = EolPageId.of("999999999");
    }

    public static class Synonyms {

        private Synonyms() {
        }

        /** "Animalia": accepted taxon Metazoa. */
        public static class Animalia {
            public static final EolSynonymName name = EolSynonymName.of("syn-000001680935");
        }

        /** "Plantae": accepted taxon Archaeplastida. */
        public static class Plantae {
            public static final EolSynonymName name = EolSynonymName.of("syn-000001680852");
        }

        public static class NotFound {
            public static final EolSynonymName name = EolSynonymName.of("syn-999999999999");
        }
    }

    public static class Releases {

        private Releases() {
        }

        public static class Dh32 {
            public static final EolReleaseName name = EolReleaseName.of("dh-3-2");
        }

        public static class NotFound {
            public static final EolReleaseName name = EolReleaseName.of("dh-9-9");
        }
    }
}
