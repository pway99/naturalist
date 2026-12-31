package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;

/**
 * Hardcoded identifiers for the TraitBank seed sample (June 2026 snapshot). Trait and metadata names are EOL's own
 * {@code eol_pk}s, lowercased; term names are the hashes of their URIs. {@code NotFound} holds names guaranteed absent
 * from the sample.
 */
public class TestEolTraitIdentifiers {

    private TestEolTraitIdentifiers() {
    }

    public static class Pages {

        private Pages() {
        }

        public static final EolPageId ApisMellifera = EolPageId.of("1045608");
        public static final EolPageId Metazoa = EolPageId.of("1");
        public static final EolPageId Araneae = EolPageId.of("166");
        public static final EolPageId Endopterygota = EolPageId.of("3016961");
        /** Danaus plexippus: one own record and four inherited ones, two of them feeding structure. */
        public static final EolPageId DanausPlexippus = EolPageId.of("2682739");
        /** Stagmomantis californica: three own geographic distribution records. */
        public static final EolPageId Stagmomantis = EolPageId.of("396549");
        /** Battus philenor, the pipevine swallowtail: the subject of five interaction records and the object of one. */
        public static final EolPageId BattusPhilenor = EolPageId.of("130502");
        /** Raphanus sativus, the radish: the swallowtail visits its flowers, in two records. */
        public static final EolPageId RaphanusSativus = EolPageId.of("51600284");
        /** Helianthus annuus, the sunflower: the swallowtail visits its flowers, in one record. */
        public static final EolPageId HelianthusAnnuus = EolPageId.of("468106");
        /** Aristolochia erecta: a host of the swallowtail, by the HOSTS database. */
        public static final EolPageId AristolochiaErecta = EolPageId.of("596606");
        /** Aristolochia californica, the California pipevine: the swallowtail's food, and in no EOL tree at all. */
        public static final EolPageId OutsideTheHierarchy = EolPageId.of("596608");
        /** Trifolium repens, white clover: the bee visits its flowers. */
        public static final EolPageId TrifoliumRepens = EolPageId.of("703436");
        /** Argiope aurantia: preys on the swallowtail. */
        public static final EolPageId ArgiopeAurantia = EolPageId.of("1194666");
        /** Phidippus audax: preys on the bee. */
        public static final EolPageId PhidippusAudax = EolPageId.of("1213655");
        /** Sceloporus occidentalis: eats the bee. */
        public static final EolPageId SceloporusOccidentalis = EolPageId.of("790717");
        public static final EolPageId NotFound = EolPageId.of("999999999");
    }

    public static class Traits {

        private Traits() {
        }

        /** Apis mellifera's first appearance in the fossil record: a measurement, with a hex {@code eol_pk}. */
        public static class ApisFirstAppearance {
            public static final EolTraitName name = EolTraitName.of("07c1fd53bbb7eb438c61080213d7dda5");
        }

        /** Apis mellifera's geographic distribution: a term value, a compiler (an ORCID) and two references. */
        public static class ApisDistribution {
            public static final EolTraitName name = EolTraitName.of("r101-pk131217610");
        }

        /** Quercus depressipes' population trend: a literal value; page 1151244 is not in the DH seed slice. */
        public static class QuercusDepressipesPopulationTrend {
            public static final EolTraitName name = EolTraitName.of("r6-pk245938866");
        }

        /** Endopterygota's developmental mode (holometabolous): inherited by Apis mellifera and Danaus plexippus. */
        public static class EndopterygotaDevelopmentalMode {
            public static final EolTraitName name = EolTraitName.of("r1118-pk204111246");
        }

        public static class NotFound {
            public static final EolTraitName name = EolTraitName.of("r999-pk999999999");
        }
    }

    public static class Metadata {

        private Metadata() {
        }

        /** A reference of {@link Traits.ApisDistribution}. */
        public static class ApisDistributionReference {
            public static final EolMetadataName name = EolMetadataName.of("reference-13915381");
        }

        /** The other reference of {@link Traits.ApisDistribution}. */
        public static class ApisDistributionSecondReference {
            public static final EolMetadataName name = EolMetadataName.of("reference-13915382");
        }

        public static class NotFound {
            public static final EolMetadataName name = EolMetadataName.of("reference-999999999");
        }
    }

    public static class Terms {

        private Terms() {
        }

        public static class Habitat {
            public static final EolTermUri uri = EolTermUri.of("http://purl.obolibrary.org/obo/RO_0002303");
            public static final EolTermName name = EolTermName.of("t-ef4946b7d127fac309b6");
        }

        public static class FirstAppearance {
            public static final EolTermUri uri = EolTermUri.of("http://eol.org/schema/terms/FossilFirst");
            public static final EolTermName name = EolTermName.of("t-5f01428c8a05ca7be29f");
        }

        public static class BodyLength {
            public static final EolTermUri uri = EolTermUri.of("http://purl.obolibrary.org/obo/CMO_0000013");
        }

        public static class GeographicDistribution {
            public static final EolTermUri uri = EolTermUri.of("http://eol.org/schema/terms/Present");
        }

        public static class DevelopmentalMode {
            public static final EolTermUri uri = EolTermUri.of("http://eol.org/schema/terms/DevelopmentalMode");
        }

        public static class Cellularity {
            public static final EolTermUri uri = EolTermUri.of("http://purl.obolibrary.org/obo/PATO_0001992");
        }

        public static class FeedingStructure {
            public static final EolTermUri uri = EolTermUri.of("https://eol.org/schema/terms/FeedingStructure");
        }

        public static class VisitFlowersOf {
            public static final EolTermUri uri = EolTermUri.of("http://purl.obolibrary.org/obo/RO_0002622");
        }

        public static class Eat {
            public static final EolTermUri uri = EolTermUri.of("http://purl.obolibrary.org/obo/RO_0002470");
        }

        public static class PreyOn {
            public static final EolTermUri uri = EolTermUri.of("http://purl.obolibrary.org/obo/RO_0002439");
        }

        public static class HaveHost {
            public static final EolTermUri uri = EolTermUri.of("http://purl.obolibrary.org/obo/RO_0002454");
        }

        /** Biting-chewing mouthparts: a value term with a parent. */
        public static class BitingChewing {
            public static final EolTermName name = EolTermName.of("t-174960ae2c7a4758a7ec");
        }

        public static class NotFound {
            public static final EolTermUri uri = EolTermUri.of("http://example.org/terms/unobtainium");
            public static final EolTermName name = EolTermName.forUri(uri);
        }
    }

    public static class Resources {

        private Resources() {
        }

        /** CC-BY-4.0, from its Zenodo record. */
        public static class PaleobiologyDatabase {
            public static final EolResourceName name = EolResourceName.of("resource-452");
        }

        /** Global Biotic Interactions: licence unknown, so only ten hand-checked records, each open at its source. */
        public static class GlobalBioticInteractions {
            public static final EolResourceName name = EolResourceName.of("resource-396");
        }

        public static class NotFound {
            public static final EolResourceName name = EolResourceName.of("resource-999999");
        }
    }

    public static class InheritedTraits {

        private InheritedTraits() {
        }

        /** Apis mellifera inherits Endopterygota's developmental mode. */
        public static class ApisDevelopmentalMode {
            public static final EolInheritedTraitName name = EolInheritedTraitName.of("1045608-r1118-pk204111246");
        }

        /** Araneae inherits Metazoa's cellularity. */
        public static class AraneaeCellularity {
            public static final EolInheritedTraitName name = EolInheritedTraitName.of("166-r1194-pk287629543");
        }

        public static class NotFound {
            public static final EolInheritedTraitName name = EolInheritedTraitName.of("999999999-r999-pk999999999");
        }
    }

    public static class Releases {

        private Releases() {
        }

        public static class June2026 {
            public static final EolTraitReleaseName name = EolTraitReleaseName.of("traits-2026-06-26");
        }

        public static class NotFound {
            public static final EolTraitReleaseName name = EolTraitReleaseName.of("traits-1999-01-01");
        }
    }
}
