package com.naturalist.library;

import com.naturalist.authority.CitationName;

import java.util.UUID;

public class TestLibraryIdentifiers {

    public static class Citations {

        public static final CitationName EolSwallowtail =
                CitationName.of("eol-battus-philenor-130502");

        public static final CitationName EolLepidoptera =
                CitationName.of("eol-lepidoptera-747");

        public static final CitationName EolGreenLacewing =
                CitationName.of("eol-chrysoperla-rufilabris-2774541");

        public static final CitationName EolMonarchButterfly =
                CitationName.of("eol-danaus-plexippus-2682739");

        public static final CitationName EolHoneyBee =
                CitationName.of("eol-apis-mellifera-1045608");

        public static final CitationName EolFruitFly =
                CitationName.of("eol-drosophila-melanogaster-733739");

        public static final CitationName EolFunebris =
                CitationName.of("eol-drosophila-funebris-733824");

        public static final CitationName EolAmericanCockroach =
                CitationName.of("eol-periplaneta-americana-1076920");

        public static final CitationName EolWesternTermite =
                CitationName.of("eol-reticulitermes-hesperus-469438");

        public static final CitationName EolBeewolf =
                CitationName.of("eol-philanthus-gibbosus-104130");

        public static class Associations {

            private Associations() {
            }

            public static final CitationAssociationId EolLepidopteraOnLepidoptera =
                    CitationAssociationId.of(
                            UUID.fromString("019f0001-a001-7001-8001-a00000000001"));

            public static final CitationAssociationId EolSwallowtailOnBattusPhilenor =
                    CitationAssociationId.of(
                            UUID.fromString("019f0001-a002-7002-8002-a00000000002"));

            public static final CitationAssociationId EolHoneyBeeOnApisMellifera =
                    CitationAssociationId.of(
                            UUID.fromString("019f0001-a004-7004-8004-a00000000004"));

            public static class NotFound {
                public static final CitationAssociationId id =
                        CitationAssociationId.of(
                                UUID.fromString("019f0001-ffff-7fff-bfff-ffffffffffff"));
            }
        }

        public static class NotFound {
            public static final CitationName name =
                    CitationName.of("eol-unobtainium-bug-9999999");
        }
    }

    public static class ReferenceSites {

        public static final ReferenceSiteId Eol =
                ReferenceSiteId.of(UUID.fromString("019f0001-b001-7001-8001-b00000000001"));

        public static final ReferenceSiteId INaturalist =
                ReferenceSiteId.of(UUID.fromString("019f0001-b002-7002-8002-b00000000002"));

        public static final ReferenceSiteId Wikipedia =
                ReferenceSiteId.of(UUID.fromString("019f0001-b003-7003-8003-b00000000003"));

        public static class NotFound {
            public static final ReferenceSiteId id =
                    ReferenceSiteId.of(UUID.fromString("019f0001-bfff-7fff-bfff-bfffffffffff"));
        }
    }

    public static class Concepts {

        public static final ConceptName Clade = ConceptName.of("clade");

        public static final ConceptName CladeTaxonomyRelation =
                ConceptName.of("clade-taxonomy-relation");

        public static class NotFound {
            public static final ConceptName name = ConceptName.of("unobtainium-concept");
        }
    }

    public static class GlossaryTerms {

        public static final GlossaryTermName Conspicuous = GlossaryTermName.of("conspicuous");

        public static final GlossaryTermName Diagnostic = GlossaryTermName.of("diagnostic");

        public static class NotFound {
            public static final GlossaryTermName name = GlossaryTermName.of("unobtainium-term");
        }
    }
}
