package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link EolHierarchyRepository.SynonymRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 */
interface EolSynonymRepositoryTest extends EntityRepositoryTest<EolSynonymName, EolSynonym> {

    @Override
    EolHierarchyRepository.SynonymRepository repository();

    @Override
    default TestEntitySource<EolSynonymName, EolSynonym> source() {
        return db.getNamed(EolSynonymTestEntitySource.class);
    }

    @Override
    default EolSynonymName notFoundName() {
        return TestEolHierarchyIdentifiers.Synonyms.NotFound.name;
    }

    @Override
    default List<EolSynonymName> knownEntityNames() {
        return List.of(
                TestEolHierarchyIdentifiers.Synonyms.Animalia.name,
                TestEolHierarchyIdentifiers.Synonyms.Plantae.name);
    }

    @Override
    default EolSynonym newEntity() {
        return new EolSynonym(
                EolSynonymName.of("syn-900000000001"),
                TestEolHierarchyIdentifiers.Taxa.Metazoa.name,
                "Testus novus",
                "Testus novus",
                null,
                EolRank.of("species"),
                provenance());
    }

    @Override
    default EolSynonym ghostEntity() {
        // The update fails on the missing entity before any foreign key is checked.
        return new EolSynonym(
                EolSynonymName.of("syn-900000000002"),
                EolTaxonName.of("eol-900000000003"),
                "Testus ghostus",
                "Testus ghostus",
                null,
                EolRank.of("species"),
                provenance());
    }

    @Override
    default EolSynonym modifiedEntity(EolSynonym original) {
        Observer.forClass(EolSynonymRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new EolSynonym(
                original.name(),
                original.acceptedTaxon(),
                original.scientificName() + " modified",
                original.canonicalName(),
                original.authorship(),
                original.rank(),
                original.provenance());
    }

    private static EolProvenance provenance() {
        return new EolProvenance("patch3.2", "patch3:900000000001", null);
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
        assertThatThrownBy(() -> repository().getBySearchName(EolSearchName.of("Animalia"), EolRank.of(" ")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("rank");
    }

    @Test
    default void getBySearchName_animalia() {
        assertThat(repository().getBySearchName(EolSearchName.of("Animalia"), null))
                .extracting(EolSynonym::name)
                .contains(TestEolHierarchyIdentifiers.Synonyms.Animalia.name);
    }

    @Test
    default void getBySearchName_rankFilters() {
        assertThat(repository().getBySearchName(EolSearchName.of("Animalia"), EolRank.of("species"))).isEmpty();
    }

    @Test
    default void getByAcceptedTaxon_rejectsNull() {
        assertThatThrownBy(() -> repository().getByAcceptedTaxon(null, PageRequest.of(0, 5)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("accepted");
        assertThatThrownBy(() -> repository().getByAcceptedTaxon(
                TestEolHierarchyIdentifiers.Taxa.Metazoa.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("request");
    }

    @Test
    default void getByAcceptedTaxon_metazoa() {
        Page<EolSynonym> page = repository().getByAcceptedTaxon(
                TestEolHierarchyIdentifiers.Taxa.Metazoa.name, PageRequest.of(0, 50));

        assertThat(page.content()).extracting(EolSynonym::name)
                .contains(TestEolHierarchyIdentifiers.Synonyms.Animalia.name);
        assertThat(page.content()).allSatisfy(synonym -> assertThat(synonym.acceptedTaxon())
                .isEqualTo(TestEolHierarchyIdentifiers.Taxa.Metazoa.name));
    }

    @Test
    default void getByAcceptedTaxon_unknown_isEmpty() {
        assertThat(repository().getByAcceptedTaxon(
                TestEolHierarchyIdentifiers.Taxa.NotFound.name, PageRequest.of(0, 5)).content()).isEmpty();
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

    @Test
    default void getBySearchNames_matchesEachName() {
        assertThat(repository().getBySearchNames(Set.of(
                EolSearchName.of("Animalia"),
                EolSearchName.of("plantae"),
                EolSearchName.of("Nonexistus nothing"))))
                .extracting(EolSynonym::name)
                .contains(
                        TestEolHierarchyIdentifiers.Synonyms.Animalia.name,
                        TestEolHierarchyIdentifiers.Synonyms.Plantae.name);
    }
}
