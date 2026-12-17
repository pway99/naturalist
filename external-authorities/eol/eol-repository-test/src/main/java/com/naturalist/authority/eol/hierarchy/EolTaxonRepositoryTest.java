package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link EolHierarchyRepository.TaxonRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 */
interface EolTaxonRepositoryTest extends EntityRepositoryTest<EolTaxonName, EolTaxon> {

    @Override
    EolHierarchyRepository.TaxonRepository repository();

    @Override
    default TestEntitySource<EolTaxonName, EolTaxon> source() {
        return db.getNamed(EolTaxonTestEntitySource.class);
    }

    @Override
    default EolTaxonName notFoundName() {
        return TestEolHierarchyIdentifiers.Taxa.NotFound.name;
    }

    @Override
    default List<EolTaxonName> knownEntityNames() {
        return List.of(
                TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name,
                TestEolHierarchyIdentifiers.Taxa.Araneae.name);
    }

    @Override
    default EolTaxon newEntity() {
        return new EolTaxon(
                EolTaxonName.of("eol-900000000001"),
                TestEolHierarchyIdentifiers.Taxa.Metazoa.name,
                "Testus novus",
                "Testus novus",
                null,
                EolRank.of("species"),
                null,
                null,
                provenance());
    }

    @Override
    default EolTaxon ghostEntity() {
        // The update fails on the missing entity before any foreign key is checked.
        return new EolTaxon(
                EolTaxonName.of("eol-900000000002"),
                EolTaxonName.of("eol-900000000003"),
                "Testus ghostus",
                "Testus ghostus",
                null,
                EolRank.of("species"),
                null,
                null,
                provenance());
    }

    @Override
    default EolTaxon modifiedEntity(EolTaxon original) {
        Observer.forClass(EolTaxonRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new EolTaxon(
                original.name(),
                original.parent(),
                original.scientificName() + " modified",
                original.canonicalName(),
                original.authorship(),
                original.rank(),
                original.pageId(),
                original.landmark(),
                original.provenance());
    }

    private static EolProvenance provenance() {
        return new EolProvenance("patch3.2", "patch3:900000000001", null);
    }

    @Test
    default void getByPageId_rejectsNull() {
        assertThatThrownBy(() -> repository().getByPageId(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageId");
    }

    @Test
    default void getByPageId_apisMellifera() {
        Optional<EolTaxon> found = repository().getByPageId(TestEolHierarchyIdentifiers.PageIds.ApisMellifera);

        assertThat(found).map(EolTaxon::name)
                .contains(TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name);
    }

    @Test
    default void getByPageId_notFound_isEmpty() {
        assertThat(repository().getByPageId(TestEolHierarchyIdentifiers.PageIds.NotFound)).isEmpty();
    }

    @Test
    default void getByPageIds_rejectsNull() {
        assertThatThrownBy(() -> repository().getByPageIds(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageIds");
    }

    @Test
    default void getByPageIds_skipsUnknown() {
        List<EolTaxon> found = repository().getByPageIds(Set.of(
                TestEolHierarchyIdentifiers.PageIds.ApisMellifera,
                TestEolHierarchyIdentifiers.PageIds.NotFound));

        assertThat(found).extracting(EolTaxon::name)
                .containsExactly(TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name);
    }

    @Test
    default void getLineage_rejectsNull() {
        assertThatThrownBy(() -> repository().getLineage(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    @Test
    default void getLineage_apisMellifera_isRootFirst() {
        List<EolTaxon> lineage = repository().getLineage(TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name);

        assertThat(lineage.getFirst().name()).isEqualTo(TestEolHierarchyIdentifiers.Taxa.Life.name);
        assertThat(lineage.getLast().name()).isEqualTo(TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name);
        assertThat(lineage).extracting(EolTaxon::name)
                .contains(TestEolHierarchyIdentifiers.Taxa.Hymenoptera.name);
        for (int i = 1; i < lineage.size(); i++) {
            assertThat(lineage.get(i).parent()).isEqualTo(lineage.get(i - 1).name());
        }
    }

    @Test
    default void getLineageByPageId_rejectsNull() {
        assertThatThrownBy(() -> repository().getLineageByPageId(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageId");
    }

    @Test
    default void getLineageByPageId_matchesGetLineage() {
        assertThat(repository().getLineageByPageId(TestEolHierarchyIdentifiers.PageIds.ApisMellifera))
                .isEqualTo(repository().getLineage(TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name));
    }

    @Test
    default void getLineageByPageId_notFound_isEmpty() {
        assertThat(repository().getLineageByPageId(TestEolHierarchyIdentifiers.PageIds.NotFound)).isEmpty();
    }

    @Test
    default void getLineagesByPageIds_rejectsNull() {
        assertThatThrownBy(() -> repository().getLineagesByPageIds(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageIds");
    }

    @Test
    default void getLineagesByPageIds_empty_isEmpty() {
        assertThat(repository().getLineagesByPageIds(Set.of())).isEmpty();
    }

    @Test
    default void getLineagesByPageIds_skipsUnknown_andMatchesSingleLineage() {
        Map<EolPageId, List<EolTaxon>> lineages = repository().getLineagesByPageIds(Set.of(
                TestEolHierarchyIdentifiers.PageIds.ApisMellifera,
                TestEolHierarchyIdentifiers.PageIds.NotFound,
                TestEolHierarchyIdentifiers.PageIds.Araneae));

        assertThat(lineages).containsOnlyKeys(
                TestEolHierarchyIdentifiers.PageIds.ApisMellifera,
                TestEolHierarchyIdentifiers.PageIds.Araneae);
        assertThat(lineages.get(TestEolHierarchyIdentifiers.PageIds.ApisMellifera))
                .isEqualTo(repository().getLineageByPageId(TestEolHierarchyIdentifiers.PageIds.ApisMellifera));
        assertThat(lineages.get(TestEolHierarchyIdentifiers.PageIds.Araneae))
                .isEqualTo(repository().getLineageByPageId(TestEolHierarchyIdentifiers.PageIds.Araneae));
    }

    @Test
    default void getLineage_ofLife_isLifeAlone() {
        assertThat(repository().getLineage(TestEolHierarchyIdentifiers.Taxa.Life.name))
                .extracting(EolTaxon::name)
                .containsExactly(TestEolHierarchyIdentifiers.Taxa.Life.name);
    }

    @Test
    default void getLineage_notFound_isEmpty() {
        assertThat(repository().getLineage(TestEolHierarchyIdentifiers.Taxa.NotFound.name)).isEmpty();
    }

    @Test
    default void getLineage_passesThroughUnrankedAndPageless() {
        // Endopterygota is unranked; the Apis chain passes through it.
        assertThat(repository().getLineage(TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name))
                .extracting(EolTaxon::name)
                .contains(TestEolHierarchyIdentifiers.Taxa.Endopterygota.name);
        // The second page-less taxon is a child of the first; both appear in its chain.
        assertThat(repository().getLineage(TestEolHierarchyIdentifiers.Taxa.AlsoWithoutPageId.name))
                .extracting(EolTaxon::name)
                .contains(TestEolHierarchyIdentifiers.Taxa.WithoutPageId.name);
    }

    @Test
    default void getChildren_rejectsNull() {
        assertThatThrownBy(() -> repository().getChildren(null, PageRequest.of(0, 2)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("parent");
        assertThatThrownBy(() -> repository().getChildren(TestEolHierarchyIdentifiers.Taxa.Danaus.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("request");
    }

    @Test
    default void getChildren_pagesInCanonicalOrder() {
        Page<EolTaxon> first = repository().getChildren(
                TestEolHierarchyIdentifiers.Taxa.Danaus.name, PageRequest.of(0, 2));
        Page<EolTaxon> second = repository().getChildren(
                TestEolHierarchyIdentifiers.Taxa.Danaus.name, PageRequest.of(1, 2));

        assertThat(first.content()).extracting(EolTaxon::canonicalName)
                .containsExactly("Danaus cleophile", "Danaus eresimus");
        assertThat(first.hasNext()).isTrue();
        assertThat(second.content()).extracting(EolTaxon::canonicalName)
                .containsExactly("Danaus genutia", "Danaus infumatus");
    }

    @Test
    default void getChildren_ofLeaf_isEmpty() {
        assertThat(repository().getChildren(
                TestEolHierarchyIdentifiers.Taxa.DanausPlexippus.name, PageRequest.of(0, 2)).content()).isEmpty();
    }

    @Test
    default void countChildren_danaus_isItsFiveSpecies() {
        assertThat(repository().countChildren(TestEolHierarchyIdentifiers.Taxa.Danaus.name)).isEqualTo(5);
    }

    @Test
    default void countChildren_ofLeaf_isZero() {
        assertThat(repository().countChildren(TestEolHierarchyIdentifiers.Taxa.DanausPlexippus.name)).isZero();
    }

    @Test
    default void countChildren_rejectsNull() {
        assertThatThrownBy(() -> repository().countChildren(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("parent");
    }

    @Test
    default void countChildrenByPageIds_rejectsNull() {
        assertThatThrownBy(() -> repository().countChildrenByPageIds(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("parents");
    }

    @Test
    default void countChildrenByPageIds_empty_isEmpty() {
        assertThat(repository().countChildrenByPageIds(Set.of())).isEmpty();
    }

    @Test
    default void countChildrenByPageIds_twoPages_areAnsweredTogetherAsEachIsAlone() {
        EolPageId danaus = repository().getByName(TestEolHierarchyIdentifiers.Taxa.Danaus.name).orElseThrow().pageId();

        Map<EolPageId, Integer> counts = repository().countChildrenByPageIds(Set.of(danaus,
                TestEolHierarchyIdentifiers.PageIds.DanausPlexippus, TestEolHierarchyIdentifiers.PageIds.NotFound));

        assertThat(counts).containsOnlyKeys(danaus, TestEolHierarchyIdentifiers.PageIds.DanausPlexippus);
        assertThat(counts.get(danaus))
                .isEqualTo(repository().countChildren(TestEolHierarchyIdentifiers.Taxa.Danaus.name))
                .isEqualTo(5);
        assertThat(counts.get(TestEolHierarchyIdentifiers.PageIds.DanausPlexippus)).isZero();
    }

    @Test
    default void getBySearchName_rejectsNull() {
        assertThatThrownBy(() -> repository().getBySearchName(null, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    /** A rank that fails {@link EolRank}'s own invariants (blank) is refused; a null rank means "any rank". */
    @Test
    default void getBySearchName_rejectsAnInvalidRank() {
        assertThatThrownBy(() -> repository().getBySearchName(EolSearchName.of("Danaus plexippus"), EolRank.of(" ")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("rank");
    }

    @Test
    default void getBySearchName_rankMarkerAndDiacriticsMatch() {
        assertThat(repository().getBySearchName(EolSearchName.of("Danaus  plexippus"), null))
                .extracting(EolTaxon::name)
                .containsExactly(TestEolHierarchyIdentifiers.Taxa.DanausPlexippus.name);
    }

    @Test
    default void getBySearchName_homonym_returnsBoth() {
        assertThat(repository().getBySearchName(EolSearchName.of("Morus"), EolRank.of("genus")))
                .extracting(EolTaxon::name)
                .containsExactlyInAnyOrder(
                        TestEolHierarchyIdentifiers.Taxa.HomonymPlant.name,
                        TestEolHierarchyIdentifiers.Taxa.HomonymAnimal.name);
    }

    @Test
    default void getBySearchName_rankFilters() {
        assertThat(repository().getBySearchName(EolSearchName.of("Morus"), EolRank.of("species"))).isEmpty();
    }

    @Test
    default void getBySearchName_unknownName_isEmpty() {
        assertThat(repository().getBySearchName(EolSearchName.of("Nonexistus nothing"), null)).isEmpty();
    }

    @Test
    default void getLineages_rejectsNull() {
        assertThatThrownBy(() -> repository().getLineages(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("names");
    }

    @Test
    default void getLineages_empty_isEmpty() {
        assertThat(repository().getLineages(Set.of())).isEmpty();
    }

    /** Page-less taxa included: the batched read by name is how their lineages are read together. */
    @Test
    default void getLineages_skipsUnknown_andMatchesSingleLineage() {
        Map<EolTaxonName, List<EolTaxon>> lineages = repository().getLineages(Set.of(
                TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name,
                TestEolHierarchyIdentifiers.Taxa.AlsoWithoutPageId.name,
                TestEolHierarchyIdentifiers.Taxa.NotFound.name));

        assertThat(lineages).containsOnlyKeys(
                TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name,
                TestEolHierarchyIdentifiers.Taxa.AlsoWithoutPageId.name);
        assertThat(lineages.get(TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name))
                .isEqualTo(repository().getLineage(TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name));
        assertThat(lineages.get(TestEolHierarchyIdentifiers.Taxa.AlsoWithoutPageId.name))
                .isEqualTo(repository().getLineage(TestEolHierarchyIdentifiers.Taxa.AlsoWithoutPageId.name));
    }

    @Test
    default void getBySearchNames_rejectsNull() {
        assertThatThrownBy(() -> repository().getBySearchNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("names");
    }

    @Test
    default void getBySearchNames_empty_isEmpty() {
        assertThat(repository().getBySearchNames(Set.of())).isEmpty();
    }

    /** Every rank: the caller filters by rank, since each name in the batch may carry its own. */
    @Test
    default void getBySearchNames_matchesEachName() {
        assertThat(repository().getBySearchNames(Set.of(
                EolSearchName.of("Morus"),
                EolSearchName.of("Danaus  plexippus"),
                EolSearchName.of("Nonexistus nothing"))))
                .extracting(EolTaxon::name)
                .containsExactlyInAnyOrder(
                        TestEolHierarchyIdentifiers.Taxa.HomonymPlant.name,
                        TestEolHierarchyIdentifiers.Taxa.HomonymAnimal.name,
                        TestEolHierarchyIdentifiers.Taxa.DanausPlexippus.name);
    }
}
