package com.naturalist.authority.eol.traits;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolPartner.Side;
import com.naturalist.data.TestDataHelper;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Constraint;
import com.naturalist.observability.Observer;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class EolTraitInvariantsTest {

    private static final Observer observer = Observer.forClass(EolTraitInvariantsTest.class);
    private static final String MD5 = "0123456789abcdef0123456789abcdef";
    private static final LocalDate SNAPSHOT = LocalDate.of(2026, 6, 26);
    private static final EolTermUri HABITAT = EolTermUri.of("http://purl.obolibrary.org/obo/RO_0002303");
    private static final EolTermUri FOREST = EolTermUri.of("http://purl.obolibrary.org/obo/ENVO_01000174");
    private static final EolTermUri REFERENCE = EolTermUri.of("http://eol.org/schema/reference/referenceID");
    private static final EolTermUri ORCID = EolTermUri.of("https://orcid.org/0000-0002-1825-0097");
    private static final EolTraitName TRAIT = EolTraitName.fromTraitPk("R573-PK211621440");
    private static final EolPageId PAGE = EolPageId.of("1045608");

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static EolTrait trait(EolTermUri predicate) {
        return new EolTrait(TRAIT, PAGE, EolResourceName.forResourceId(573), predicate,
                EolTraitValue.TermValue.of(FOREST), "Apis mellifera", "https://example.org/source", null, null,
                null, null, null, null, null, Set.of(ORCID), Set.of(), Set.of(),
                List.of(EolMetadataName.of("reference-145775814")));
    }

    private static EolResource resource(EolResourceName name, EolLicence licence, EolLicence.Origin origin) {
        return new EolResource(name, 499, "Global Biotic Interactions", "GloBI",
                WebAddress.of("https://www.globalbioticinteractions.org"), null, 12, "13456789", licence, origin);
    }

    private static EolTraitRelease release(EolTraitReleaseName name, String md5) {
        return new EolTraitRelease(name, SNAPSHOT, "15705963", md5, EolLicence.CC_BY_4_0, Instant.EPOCH,
                11L, 5L, 3L, 1L);
    }

    private static String violations(String method, NamedEntity<?> entity) {
        return observer.forMethod(method).namedEntity(entity, "entity").violations().stream()
                .map(Constraint::name).collect(Collectors.joining(","));
    }

    @Test
    void trait_valid() {
        assertThat(violations("trait_valid", trait(HABITAT))).isEmpty();
        assertThat(trait(HABITAT).traitPk()).isEqualTo("R573-PK211621440");
    }

    @Test
    void trait_withBlankPredicateUri_isInvalid() {
        assertThat(violations("trait_withBlankPredicateUri_isInvalid", trait(EolTermUri.of(" "))))
                .contains("predicate");
    }

    @Test
    void trait_nullCollections_becomeEmpty_andAreCounted() {
        EolTrait trait = new EolTrait(TRAIT, PAGE, EolResourceName.forResourceId(573), HABITAT,
                EolTraitValue.Literal.of("forest edge"), null, null, null, null, null, null, null, null, null,
                null, null, null, null);

        assertThat(trait.compilers()).isEmpty();
        assertThat(trait.contributors()).isEmpty();
        assertThat(trait.determinedBy()).isEmpty();
        assertThat(trait.metadata()).isEmpty();
        assertThat(violations("trait_nullCollections_becomeEmpty_andAreCounted", trait)).isEmpty();
        for (String name : List.of("compilers", "contributors", "determinedBy", "metadata")) {
            assertThat(counts.violations("EolTrait.constructor." + name)).as(name).hasSize(1);
        }
    }

    @Test
    void metadata_valid() {
        EolTraitMetadata metadata = new EolTraitMetadata(EolMetadataName.of("reference-145775814"), REFERENCE,
                EolTraitValue.Literal.of("Smith, J. (2001). Bees."));

        assertThat(violations("metadata_valid", metadata)).isEmpty();
    }

    @Test
    void metadata_withPageValue_isInvalid() {
        EolTraitMetadata metadata = new EolTraitMetadata(EolMetadataName.of("metatrait-1"), REFERENCE,
                EolTraitValue.PageValue.of(PAGE));

        assertThat(violations("metadata_withPageValue_isInvalid", metadata)).contains("notPageValue");
    }

    @Test
    void term_valid() {
        EolTerm term = new EolTerm(EolTermName.forUri(FOREST), FOREST, "forest", EolTerm.Kind.VALUE, Set.of(HABITAT));

        assertThat(violations("term_valid", term)).isEmpty();
    }

    @Test
    void term_whoseNameIsNotItsUrisHash_isInvalid() {
        EolTerm term = new EolTerm(EolTermName.forUri(HABITAT), FOREST, "forest", null, null);

        assertThat(violations("term_whoseNameIsNotItsUrisHash_isInvalid", term)).contains("nameMatchesUri");
    }

    @Test
    void resource_valid() {
        assertThat(violations("resource_valid",
                resource(EolResourceName.forResourceId(499), EolLicence.CC0_1_0, EolLicence.Origin.ZENODO)))
                .isEmpty();
        assertThat(violations("resource_valid",
                resource(EolResourceName.forResourceId(499), EolLicence.UNKNOWN, EolLicence.Origin.NONE)))
                .isEmpty();
    }

    @Test
    void resource_unknownLicenceWithZenodoOrigin_isInvalid() {
        assertThat(violations("resource_unknownLicenceWithZenodoOrigin_isInvalid",
                resource(EolResourceName.forResourceId(499), EolLicence.UNKNOWN, EolLicence.Origin.ZENODO)))
                .contains("licenceOriginMatchesLicence");
        assertThat(violations("resource_unknownLicenceWithZenodoOrigin_isInvalid",
                resource(EolResourceName.forResourceId(499), EolLicence.CC0_1_0, EolLicence.Origin.NONE)))
                .contains("licenceOriginMatchesLicence");
    }

    @Test
    void resource_nameNotItsId_isInvalid() {
        assertThat(violations("resource_nameNotItsId_isInvalid",
                resource(EolResourceName.forResourceId(500), EolLicence.CC0_1_0, EolLicence.Origin.ZENODO)))
                .contains("nameMatchesResourceId");
    }

    @Test
    void inherited_valid() {
        EolInheritedTrait inherited = new EolInheritedTrait(EolInheritedTraitName.of(PAGE, TRAIT), PAGE, TRAIT);

        assertThat(violations("inherited_valid", inherited)).isEmpty();
    }

    @Test
    void inherited_nameNotItsParts_isInvalid() {
        EolInheritedTrait inherited = new EolInheritedTrait(EolInheritedTraitName.of(PAGE, TRAIT),
                EolPageId.of("2"), TRAIT);

        assertThat(violations("inherited_nameNotItsParts_isInvalid", inherited)).contains("nameMatchesParts");
    }

    @Test
    void release_valid() {
        assertThat(violations("release_valid", release(EolTraitReleaseName.forSnapshot(SNAPSHOT), MD5))).isEmpty();
    }

    @Test
    void release_badMd5_isInvalid() {
        assertThat(violations("release_badMd5_isInvalid", release(EolTraitReleaseName.forSnapshot(SNAPSHOT), "xyz")))
                .contains("archiveMd5");
    }

    @Test
    void release_nameNotItsSnapshot_isInvalid() {
        assertThat(violations("release_nameNotItsSnapshot_isInvalid",
                release(EolTraitReleaseName.of("traits-2024-02-01"), MD5)))
                .contains("nameMatchesSnapshot");
    }

    @Test
    void traitValue_roundTripsThroughJackson() throws Exception {
        ObjectMapper mapper = TestDataHelper.newBaseMapper();
        List<EolTraitValue> values = List.of(
                EolTraitValue.TermValue.of(FOREST),
                EolTraitValue.Measurement.of("12.5", EolTermUri.of("http://purl.obolibrary.org/obo/UO_0000015"),
                        new BigDecimal("0.125"), EolTermUri.of("http://purl.obolibrary.org/obo/UO_0000008")),
                EolTraitValue.Literal.of("forest, \"edge\"\nand <i>clearings</i>"),
                EolTraitValue.PageValue.of(PAGE));

        for (EolTraitValue value : values) {
            String json = mapper.writerFor(EolTraitValue.class).writeValueAsString(value);

            assertThat(mapper.readValue(json, EolTraitValue.class)).isEqualTo(value);
        }
        assertThat(mapper.writerFor(EolTraitValue.class).writeValueAsString(EolTraitValue.PageValue.of(PAGE)))
                .isEqualTo("{\"kind\":\"page\",\"page\":\"1045608\"}");
    }

    private static String violations(String method, EolPartnerSearch search) {
        return observer.forMethod(method).arguments(i -> i.criteria(search, "search")).violations().stream()
                .map(Constraint::name).collect(Collectors.joining(","));
    }

    private static String violations(String method, EolPartner partner) {
        return observer.forMethod(method).arguments(i -> i.readModel(partner, "partner")).violations().stream()
                .map(Constraint::name).collect(Collectors.joining(","));
    }

    @Test
    void partnerSearch_withNothingToReadOrCountApart_isValid() {
        assertThat(violations("partnerSearch_withNothingToReadOrCountApart_isValid",
                new EolPartnerSearch(PAGE, Set.of(), Set.of()))).isEmpty();
    }

    @Test
    void partnerSearch_malformedPredicateOrBlankSource_isInvalid() {
        assertThat(violations("partnerSearch_malformedPredicateOrBlankSource_isInvalid",
                new EolPartnerSearch(PAGE, Set.of(EolTermUri.of("eats")),
                        Set.of()))).contains("predicates");
        assertThat(violations("partnerSearch_malformedPredicateOrBlankSource_isInvalid",
                new EolPartnerSearch(PAGE, Set.of(HABITAT), Set.of(""))))
                .as("every text starts with an empty one").contains("sourcesHaveWords");
    }

    @Test
    void partner_countsMustAgree() {
        assertThat(violations("partner_countsMustAgree", new EolPartner(Side.SUBJECT, PAGE, HABITAT, 2, TRAIT, 0, null))).isEmpty();
        assertThat(violations("partner_countsMustAgree", new EolPartner(Side.SUBJECT, PAGE, HABITAT, 2, TRAIT, 2, TRAIT))).isEmpty();
        assertThat(violations("partner_countsMustAgree",
                new EolPartner(Side.SUBJECT, PAGE, HABITAT, 1, TRAIT, 2, TRAIT))).contains("fromSourcesWithinRecords");
        assertThat(violations("partner_countsMustAgree",
                new EolPartner(Side.SUBJECT, PAGE, HABITAT, 1, TRAIT, 0, TRAIT))).contains("firstFromSourcesWhenAny");
        assertThat(violations("partner_countsMustAgree",
                new EolPartner(Side.SUBJECT, PAGE, HABITAT, 1, TRAIT, 1, null))).contains("firstFromSourcesWhenAny");
        assertThat(violations("partner_countsMustAgree",
                new EolPartner(Side.SUBJECT, PAGE, HABITAT, 0, TRAIT, 0, null))).contains("records");
    }

    @Test
    void partner_withNoSide_isInvalid() {
        assertThat(violations("partner_withNoSide_isInvalid",
                new EolPartner(null, PAGE, HABITAT, 1, TRAIT, 0, null))).contains("side");
    }
}
