package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolPartner.Side;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PartnerCollection;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Pages;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Terms;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link EolTraitRepository.TraitRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002). The written entities here carry a
 * {@link EolTraitValue.PageValue} and, when modified, a {@link EolTraitValue.Measurement}: test code, not EOL data.
 */
interface EolTraitRepositoryTest extends EntityRepositoryTest<EolTraitName, EolTrait> {

    /** The first words of the source text of the HOSTS record of the sample. */
    String HOSTS = "Gaden S. Robinson";

    @Override
    EolTraitRepository.TraitRepository repository();

    @Override
    default TestEntitySource<EolTraitName, EolTrait> source() {
        return db.getNamed(EolTraitTestEntitySource.class);
    }

    @Override
    default EolTraitName notFoundName() {
        return TestEolTraitIdentifiers.Traits.NotFound.name;
    }

    @Override
    default List<EolTraitName> knownEntityNames() {
        return List.of(
                TestEolTraitIdentifiers.Traits.ApisFirstAppearance.name,
                TestEolTraitIdentifiers.Traits.ApisDistribution.name);
    }

    @Override
    default EolTrait newEntity() {
        return pageValued(EolTraitName.fromTraitPk("R999-PK900000001"));
    }

    @Override
    default EolTrait ghostEntity() {
        // The update fails on the missing entity before any foreign key is checked.
        return pageValued(EolTraitName.fromTraitPk("R999-PK900000002"));
    }

    private static EolTrait pageValued(EolTraitName name) {
        return new EolTrait(
                name,
                TestEolTraitIdentifiers.Pages.ApisMellifera,
                TestEolTraitIdentifiers.Resources.GlobalBioticInteractions.name,
                TestEolTraitIdentifiers.Terms.VisitFlowersOf.uri,
                EolTraitValue.PageValue.of(EolPageId.of("1151806")),
                "Apis mellifera",
                "https://www.globalbioticinteractions.org",
                "Test citation, not EOL data",
                null,
                null,
                null,
                null,
                null,
                null,
                Set.of(),
                Set.of(EolTermUri.of("https://orcid.org/0000-0002-1825-0097")),
                Set.of(),
                List.of());
    }

    @Override
    default EolTrait modifiedEntity(EolTrait original) {
        Observer.forClass(EolTraitRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new EolTrait(
                original.name(),
                original.page(),
                original.resource(),
                original.predicate(),
                EolTraitValue.Measurement.of("12 mm", EolTermUri.of("http://purl.obolibrary.org/obo/UO_0000016"),
                        new BigDecimal("1.2"), EolTermUri.of("http://purl.obolibrary.org/obo/UO_0000015")),
                original.scientificName() + " modified",
                "https://example.org/modified",
                "Modified citation",
                "Modified method",
                "Modified remarks",
                "12",
                original.sex(),
                original.lifeStage(),
                original.statisticalMethod(),
                Set.of(EolTermUri.of("https://orcid.org/0000-0002-1825-0097")),
                original.contributors(),
                original.determinedBy(),
                List.of(TestEolTraitIdentifiers.Metadata.ApisDistributionReference.name));
    }

    @Test
    default void getPredicateCounts_apisMellifera_countsOwnRecordsPerPredicate() {
        Map<EolTermUri, Integer> counts = repository().getPredicateCounts(TestEolTraitIdentifiers.Pages.ApisMellifera);

        assertThat(counts).hasSize(13)
                .containsEntry(TestEolTraitIdentifiers.Terms.BodyLength.uri, 2)
                .containsEntry(TestEolTraitIdentifiers.Terms.Habitat.uri, 1);
        assertThat(counts.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(14);
    }

    @Test
    default void getPredicateCounts_pageWithNone_isEmpty() {
        assertThat(repository().getPredicateCounts(TestEolTraitIdentifiers.Pages.NotFound)).isEmpty();
    }

    @Test
    default void getPredicateCounts_rejectsNull() {
        assertThatThrownBy(() -> repository().getPredicateCounts(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("page");
    }

    @Test
    default void getFirstPerPredicate_one_returnsOnePerPredicate() {
        List<EolTrait> first = repository().getFirstPerPredicate(TestEolTraitIdentifiers.Pages.ApisMellifera, 1);

        assertThat(first).hasSize(13);
        assertThat(first).extracting(EolTrait::predicate).doesNotHaveDuplicates();
        assertThat(first).filteredOn(trait -> trait.predicate().equals(TestEolTraitIdentifiers.Terms.BodyLength.uri))
                .extracting(EolTrait::name)
                .containsExactly(EolTraitName.of("r145-pk291513099"));
    }

    @Test
    default void getFirstPerPredicate_two_returnsBothOfAPair() {
        List<EolTrait> first = repository().getFirstPerPredicate(TestEolTraitIdentifiers.Pages.ApisMellifera, 2);

        assertThat(first).hasSize(14);
        assertThat(first).filteredOn(trait -> trait.predicate().equals(TestEolTraitIdentifiers.Terms.BodyLength.uri))
                .extracting(EolTrait::name)
                .containsExactly(EolTraitName.of("r145-pk291513099"), EolTraitName.of("r145-pk291513191"));
    }

    @Test
    default void getFirstPerPredicate_zero_isRefused() {
        assertThatThrownBy(() -> repository().getFirstPerPredicate(TestEolTraitIdentifiers.Pages.ApisMellifera, 0))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("perPredicate");
    }

    @Test
    default void getFirstPerPredicate_rejectsNull() {
        assertThatThrownBy(() -> repository().getFirstPerPredicate(null, 1))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("page");
    }

    @Test
    default void getPredicateCountsByPages_rejectsNull() {
        assertThatThrownBy(() -> repository().getPredicateCountsByPages(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pages");
    }

    @Test
    default void getPredicateCountsByPages_empty_isEmpty() {
        assertThat(repository().getPredicateCountsByPages(Set.of())).isEmpty();
    }

    @Test
    default void getPredicateCountsByPages_twoPages_areAnsweredTogetherAsEachIsAlone() {
        Map<EolPageId, Map<EolTermUri, Integer>> counts = repository().getPredicateCountsByPages(Set.of(
                TestEolTraitIdentifiers.Pages.ApisMellifera, TestEolTraitIdentifiers.Pages.Stagmomantis,
                TestEolTraitIdentifiers.Pages.NotFound));

        assertThat(counts).containsOnlyKeys(TestEolTraitIdentifiers.Pages.ApisMellifera,
                TestEolTraitIdentifiers.Pages.Stagmomantis, TestEolTraitIdentifiers.Pages.NotFound);
        assertThat(counts.get(TestEolTraitIdentifiers.Pages.ApisMellifera))
                .isEqualTo(repository().getPredicateCounts(TestEolTraitIdentifiers.Pages.ApisMellifera));
        assertThat(counts.get(TestEolTraitIdentifiers.Pages.Stagmomantis))
                .isEqualTo(repository().getPredicateCounts(TestEolTraitIdentifiers.Pages.Stagmomantis))
                .isNotEmpty();
        assertThat(counts.get(TestEolTraitIdentifiers.Pages.NotFound)).isEmpty();
    }

    @Test
    default void getFirstPerPredicateByPages_rejectsNull() {
        assertThatThrownBy(() -> repository().getFirstPerPredicateByPages(null, 1))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pages");
    }

    @Test
    default void getFirstPerPredicateByPages_zero_isRefused() {
        assertThatThrownBy(() -> repository().getFirstPerPredicateByPages(
                Set.of(TestEolTraitIdentifiers.Pages.ApisMellifera), 0))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("perPredicate");
    }

    @Test
    default void getFirstPerPredicateByPages_empty_isEmpty() {
        assertThat(repository().getFirstPerPredicateByPages(Set.of(), 1).isEmpty()).isTrue();
    }

    @Test
    default void getFirstPerPredicateByPages_twoPages_areAnsweredTogetherAsEachIsAlone() {
        EolTraitEntityCollections.TraitCollection first = repository().getFirstPerPredicateByPages(Set.of(
                TestEolTraitIdentifiers.Pages.ApisMellifera, TestEolTraitIdentifiers.Pages.Stagmomantis,
                TestEolTraitIdentifiers.Pages.NotFound), 2);

        assertThat(first.forPage(TestEolTraitIdentifiers.Pages.ApisMellifera))
                .isEqualTo(repository().getFirstPerPredicate(TestEolTraitIdentifiers.Pages.ApisMellifera, 2));
        assertThat(first.forPage(TestEolTraitIdentifiers.Pages.Stagmomantis))
                .isEqualTo(repository().getFirstPerPredicate(TestEolTraitIdentifiers.Pages.Stagmomantis, 2))
                .isNotEmpty();
        assertThat(first.forPage(TestEolTraitIdentifiers.Pages.NotFound)).as("a page with none").isEmpty();
        assertThat(first.forPage(TestEolTraitIdentifiers.Pages.Metazoa)).as("a page not asked for").isEmpty();
    }

    @Test
    default void getByPageAndPredicate_stagmomantisDistribution_pagesByName() {
        Page<EolTrait> first = repository().getByPageAndPredicate(TestEolTraitIdentifiers.Pages.Stagmomantis,
                TestEolTraitIdentifiers.Terms.GeographicDistribution.uri, PageRequest.of(0, 2));
        Page<EolTrait> second = repository().getByPageAndPredicate(TestEolTraitIdentifiers.Pages.Stagmomantis,
                TestEolTraitIdentifiers.Terms.GeographicDistribution.uri, PageRequest.of(1, 2));

        assertThat(first.content()).extracting(EolTrait::name)
                .containsExactly(EolTraitName.of("r101-pk131293564"), EolTraitName.of("r253-pk125367207"));
        assertThat(first.hasNext()).isTrue();
        assertThat(second.content()).extracting(EolTrait::name)
                .containsExactly(EolTraitName.of("r344-pk220729191"));
        assertThat(second.hasNext()).isFalse();
    }

    @Test
    default void getByPageAndPredicate_unknownPredicate_isEmptyPage() {
        Page<EolTrait> page = repository().getByPageAndPredicate(TestEolTraitIdentifiers.Pages.ApisMellifera,
                TestEolTraitIdentifiers.Terms.NotFound.uri, PageRequest.of(0, 2));

        assertThat(page.content()).isEmpty();
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    default void getByPageAndPredicate_rejectsNull() {
        assertThatThrownBy(() -> repository().getByPageAndPredicate(TestEolTraitIdentifiers.Pages.ApisMellifera,
                null, PageRequest.of(0, 2)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("predicate");
    }

    private static EolPartnerSearch search(EolPageId page, EolTermUri... predicates) {
        return new EolPartnerSearch(page, Set.of(predicates), Set.of());
    }

    /** A record that {@code page} stands in {@code predicate} to {@code value}: test code, not EOL data. */
    static EolTrait interaction(String traitPk, EolPageId page, EolTermUri predicate, EolTraitValue value,
                                @Nullable String source) {
        return new EolTrait(EolTraitName.fromTraitPk(traitPk), page,
                TestEolTraitIdentifiers.Resources.GlobalBioticInteractions.name, predicate, value,
                null, source, null, null, null, null, null, null, null, Set.of(), Set.of(), Set.of(), List.of());
    }

    /**
     * What a search of the bee answers once it is recorded as having 2,501 hosts, pages 900000001 and up, and as the host
     * of the same 2,501: the first 2,500 of each side, and all of another predicate. The mock and the database are filled
     * in ways of their own.
     */
    static void assertTheMostOfEachSide(PartnerCollection partners) {
        for (Side side : Side.values()) {
            assertThat(partners.stream()
                    .filter(partner -> partner.side() == side && partner.predicate().equals(Terms.HaveHost.uri))
                    .map(EolPartner::partner)).as(side.name())
                    .hasSize(2500).startsWith(EolPageId.of("900000001")).endsWith(EolPageId.of("900002500"));
        }
        assertThat(partners.stream().filter(partner -> partner.predicate().equals(Terms.VisitFlowersOf.uri)))
                .singleElement().extracting(EolPartner::partner).isEqualTo(Pages.TrifoliumRepens);
    }

    @Test
    default void partners_ofSubject_countsPerPredicateAndPartner() {
        PartnerCollection partners = repository().partners(search(Pages.BattusPhilenor, Terms.VisitFlowersOf.uri));

        assertThat(partners.stream()).containsExactly(
                new EolPartner(Side.SUBJECT, Pages.RaphanusSativus, Terms.VisitFlowersOf.uri, 2,
                        EolTraitName.of("r20-pk129204658"), 0, null),
                new EolPartner(Side.SUBJECT, Pages.HelianthusAnnuus, Terms.VisitFlowersOf.uri, 1,
                        EolTraitName.of("r20-pk128670744"), 0, null));
    }

    @Test
    default void partners_ofObject_findsWhoNamesThePage() {
        PartnerCollection partners = repository().partners(search(Pages.ApisMellifera,
                Terms.PreyOn.uri, Terms.Eat.uri));

        assertThat(partners.stream()).as("by predicate URI, then partner page; the bee is recorded as preying on itself")
                .containsExactly(
                        new EolPartner(Side.SUBJECT, Pages.ApisMellifera, Terms.PreyOn.uri, 1,
                                EolTraitName.of("r20-pk129861801"), 0, null),
                        new EolPartner(Side.OBJECT, Pages.ApisMellifera, Terms.PreyOn.uri, 1,
                                EolTraitName.of("r20-pk129861801"), 0, null),
                        new EolPartner(Side.OBJECT, Pages.PhidippusAudax, Terms.PreyOn.uri, 1,
                                EolTraitName.of("r20-pk129986681"), 0, null),
                        new EolPartner(Side.OBJECT, Pages.SceloporusOccidentalis, Terms.Eat.uri, 1,
                                EolTraitName.of("r20-pk129961977"), 0, null));
    }

    /** The bee's one record of preying on itself has the bee at both ends. */
    @Test
    default void partners_aRecordOfThePageAboutItself_countsOnceOnEachSide() {
        PartnerCollection partners = repository().partners(search(Pages.ApisMellifera, Terms.PreyOn.uri));

        assertThat(partners.stream().filter(partner -> partner.partner().equals(Pages.ApisMellifera))).containsExactly(
                new EolPartner(Side.SUBJECT, Pages.ApisMellifera, Terms.PreyOn.uri, 1,
                        EolTraitName.of("r20-pk129861801"), 0, null),
                new EolPartner(Side.OBJECT, Pages.ApisMellifera, Terms.PreyOn.uri, 1,
                        EolTraitName.of("r20-pk129861801"), 0, null));
    }

    /** "Prey on" has the lowest URI of the four, and comes last here because the swallowtail is the prey. */
    @Test
    default void partners_whatThePageDoesComesBeforeWhatIsDoneToIt() {
        PartnerCollection partners = repository().partners(search(Pages.BattusPhilenor, Terms.PreyOn.uri,
                Terms.Eat.uri, Terms.HaveHost.uri, Terms.VisitFlowersOf.uri));

        assertThat(partners.stream().map(partner -> partner.side() + " " + NamedValues.value(partner.partner())))
                .containsExactly(
                        "SUBJECT " + NamedValues.value(Pages.AristolochiaErecta),
                        "SUBJECT " + NamedValues.value(Pages.OutsideTheHierarchy),
                        "SUBJECT " + NamedValues.value(Pages.RaphanusSativus),
                        "SUBJECT " + NamedValues.value(Pages.HelianthusAnnuus),
                        "OBJECT " + NamedValues.value(Pages.ArgiopeAurantia));
    }

    @Test
    default void partners_countsNamedSourcesApart() {
        PartnerCollection partners = repository().partners(new EolPartnerSearch(Pages.BattusPhilenor,
                Set.of(Terms.HaveHost.uri, Terms.Eat.uri), Set.of(HOSTS, "No source starts so")));

        assertThat(partners.stream()).containsExactly(
                new EolPartner(Side.SUBJECT, Pages.AristolochiaErecta, Terms.HaveHost.uri, 1,
                        EolTraitName.of("r20-pk131170444"), 1, EolTraitName.of("r20-pk131170444")),
                new EolPartner(Side.SUBJECT, Pages.OutsideTheHierarchy, Terms.Eat.uri, 1,
                        EolTraitName.of("r20-pk128703173"), 0, null));
    }

    /** The first record of all and the first from the named sources are found apart. */
    @Test
    default void partners_firstFromSources_isTheFirstOfThoseAlone() {
        for (String traitPk : List.of("R20-PK900000032", "R20-PK900000031")) {
            repository().insert(interaction(traitPk, Pages.BattusPhilenor, Terms.VisitFlowersOf.uri,
                    EolTraitValue.PageValue.of(Pages.RaphanusSativus), HOSTS + " and others"));
        }

        PartnerCollection partners = repository().partners(new EolPartnerSearch(Pages.BattusPhilenor,
                Set.of(Terms.VisitFlowersOf.uri), Set.of(HOSTS)));

        assertThat(partners.stream()).first().isEqualTo(
                new EolPartner(Side.SUBJECT, Pages.RaphanusSativus, Terms.VisitFlowersOf.uri, 4,
                        EolTraitName.of("r20-pk129204658"), 2, EolTraitName.of("r20-pk900000031")));
    }

    /** The words are the start of the source text, letter for letter: no wildcard, and nothing from its middle. */
    @Test
    default void partners_sourcesAreLiteralFirstWords() {
        PartnerCollection partners = repository().partners(new EolPartnerSearch(Pages.BattusPhilenor,
                Set.of(Terms.HaveHost.uri), Set.of("Gaden%", "Gaden_S.", "%", "_", "Robinson", "gaden s.")));

        assertThat(partners.stream()).containsExactly(
                new EolPartner(Side.SUBJECT, Pages.AristolochiaErecta, Terms.HaveHost.uri, 1,
                        EolTraitName.of("r20-pk131170444"), 0, null));
    }

    /** Page ids are compared as numbers: 790717 comes before 1045608, though its text sorts after. */
    @Test
    default void partners_ordersByRecordsThenPage() {
        repository().insert(interaction("R20-PK900000021", Pages.SceloporusOccidentalis, Terms.PreyOn.uri,
                EolTraitValue.PageValue.of(Pages.ApisMellifera), null));
        repository().insert(interaction("R20-PK900000022", Pages.PhidippusAudax, Terms.PreyOn.uri,
                EolTraitValue.PageValue.of(Pages.ApisMellifera), null));

        PartnerCollection partners = repository().partners(search(Pages.ApisMellifera, Terms.PreyOn.uri));

        assertThat(partners.stream().filter(partner -> partner.side() == Side.OBJECT).map(EolPartner::partner))
                .containsExactly(Pages.PhidippusAudax, Pages.SceloporusOccidentalis, Pages.ApisMellifera);
    }

    /** Names are compared character by character, so r20- comes before r201-; a language's collation skips the hyphen. */
    @Test
    default void partners_firstIsTheLowestName() {
        for (String traitPk : List.of("R201-PK900000041", "R20-PK900000042")) {
            repository().insert(interaction(traitPk, Pages.ArgiopeAurantia, Terms.PreyOn.uri,
                    EolTraitValue.PageValue.of(Pages.PhidippusAudax), null));
        }

        PartnerCollection partners = repository().partners(search(Pages.ArgiopeAurantia, Terms.PreyOn.uri));

        assertThat(partners.stream().filter(partner -> partner.partner().equals(Pages.PhidippusAudax)))
                .singleElement()
                .extracting(EolPartner::first).isEqualTo(EolTraitName.of("r20-pk900000042"));
    }

    @Test
    default void partners_leavesOutRecordsWithNoPage() {
        repository().insert(interaction("R20-PK900000051", Pages.BattusPhilenor, Terms.VisitFlowersOf.uri,
                EolTraitValue.Literal.of("thistles"), null));

        PartnerCollection partners = repository().partners(search(Pages.BattusPhilenor, Terms.VisitFlowersOf.uri));

        assertThat(partners.stream().map(EolPartner::partner))
                .containsExactly(Pages.RaphanusSativus, Pages.HelianthusAnnuus);
    }

    @Test
    default void partners_noneFound_isEmpty() {
        assertThat(repository().partners(search(Pages.NotFound, Terms.Eat.uri)).isEmpty())
                .as("a page with no records").isTrue();
        assertThat(repository().partners(search(Pages.BattusPhilenor, Terms.NotFound.uri)).isEmpty())
                .as("a predicate no record states").isTrue();
        assertThat(repository().partners(search(Pages.BattusPhilenor)).isEmpty())
                .as("no predicate asked for").isTrue();
    }

    @Test
    default void partners_refusesNullAndInvalid() {
        assertThatThrownBy(() -> repository().partners(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("search");
        assertThatThrownBy(() -> repository().partners(search(EolPageId.of("not a page"), Terms.Eat.uri)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("search.page");
        assertThatThrownBy(() -> repository().partners(search(Pages.ApisMellifera, EolTermUri.of("eats"))))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("search.predicates");

        String partners = repository().getClass().getSimpleName() + ".partners.search";
        assertThat(db.counts().violations(partners)).as("no search").hasSize(1);
        assertThat(db.counts().violations(partners + ".page")).hasSize(1);
        assertThat(db.counts().violations(partners + ".predicates")).hasSize(1);
    }
}
