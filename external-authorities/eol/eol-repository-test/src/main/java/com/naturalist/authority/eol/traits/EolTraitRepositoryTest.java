package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Observer;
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
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002). The sample holds no page-valued trait (no CC0 or
 * CC-BY source has one), so the written entities here carry a {@link EolTraitValue.PageValue} and, when modified, a
 * {@link EolTraitValue.Measurement}: test code, not EOL data.
 */
interface EolTraitRepositoryTest extends EntityRepositoryTest<EolTraitName, EolTrait> {

    /** RO's "visits flowers of": the association the written entities use, added beside the sample's terms. */
    EolTermUri VISITS_FLOWERS_OF = EolTermUri.of("http://purl.obolibrary.org/obo/RO_0002622");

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

    /** The association term the written entities use as their predicate; a database adapter writes the same one. */
    static EolTerm visitsFlowersOf() {
        return new EolTerm(EolTermName.forUri(VISITS_FLOWERS_OF), VISITS_FLOWERS_OF, "visits flowers of",
                EolTerm.Kind.ASSOCIATION, Set.of());
    }

    @Override
    default EolTrait newEntity() {
        TestEntitySource<EolTermName, EolTerm> terms = db.getNamed(EolTermTestEntitySource.class);
        EolTerm predicate = visitsFlowersOf();
        if (terms.getByName(predicate.name()).isEmpty()) {
            terms.insert(predicate);
        }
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
                VISITS_FLOWERS_OF,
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

        assertThat(counts).hasSize(11)
                .containsEntry(TestEolTraitIdentifiers.Terms.BodyLength.uri, 2)
                .containsEntry(TestEolTraitIdentifiers.Terms.Habitat.uri, 1);
        assertThat(counts.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(12);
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

        assertThat(first).hasSize(11);
        assertThat(first).extracting(EolTrait::predicate).doesNotHaveDuplicates();
        assertThat(first).filteredOn(trait -> trait.predicate().equals(TestEolTraitIdentifiers.Terms.BodyLength.uri))
                .extracting(EolTrait::name)
                .containsExactly(EolTraitName.of("r145-pk291513099"));
    }

    @Test
    default void getFirstPerPredicate_two_returnsBothOfAPair() {
        List<EolTrait> first = repository().getFirstPerPredicate(TestEolTraitIdentifiers.Pages.ApisMellifera, 2);

        assertThat(first).hasSize(12);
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
        assertThat(repository().getFirstPerPredicateByPages(Set.of(), 1)).isEmpty();
    }

    @Test
    default void getFirstPerPredicateByPages_twoPages_areAnsweredTogetherAsEachIsAlone() {
        Map<EolPageId, List<EolTrait>> first = repository().getFirstPerPredicateByPages(Set.of(
                TestEolTraitIdentifiers.Pages.ApisMellifera, TestEolTraitIdentifiers.Pages.Stagmomantis,
                TestEolTraitIdentifiers.Pages.NotFound), 2);

        assertThat(first).containsOnlyKeys(TestEolTraitIdentifiers.Pages.ApisMellifera,
                TestEolTraitIdentifiers.Pages.Stagmomantis, TestEolTraitIdentifiers.Pages.NotFound);
        assertThat(first.get(TestEolTraitIdentifiers.Pages.ApisMellifera))
                .isEqualTo(repository().getFirstPerPredicate(TestEolTraitIdentifiers.Pages.ApisMellifera, 2));
        assertThat(first.get(TestEolTraitIdentifiers.Pages.Stagmomantis))
                .isEqualTo(repository().getFirstPerPredicate(TestEolTraitIdentifiers.Pages.Stagmomantis, 2))
                .isNotEmpty();
        assertThat(first.get(TestEolTraitIdentifiers.Pages.NotFound)).isEmpty();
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
}
