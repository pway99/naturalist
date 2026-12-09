package com.naturalist.clades;

import com.naturalist.RandomValue;
import com.naturalist.authority.CitationName;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link CladeRepository.ReferenceRepository}. Inherits the {@link EntityRepositoryTest}
 * cases (ADR-002) and adds the batched read by clade and the delete. Known ids match
 * {@code clades/clade-references.json}; constructed references belong to seeded clades, so the {@code clade} foreign
 * key resolves.
 */
interface CladeReferenceRepositoryTest extends EntityRepositoryTest<CladeReferenceId, CladeReference> {

    @Override
    CladeRepository.ReferenceRepository repository();

    @Override
    default TestEntitySource<CladeReferenceId, CladeReference> source() {
        return db.getNamed(CladeReferenceTestEntitySource.class);
    }

    @Override
    default CladeReferenceId notFoundName() {
        return TestCladesIdentifiers.Clades.NotFound.reference;
    }

    @Override
    default List<CladeReferenceId> knownEntityNames() {
        return List.of(
                TestCladesIdentifiers.Clades.Fabids.References.ApgIv,
                TestCladesIdentifiers.Clades.Malvids.References.ApgIv);
    }

    @Override
    default CladeReference newEntity() {
        return CladeReference.of(TestCladesIdentifiers.Clades.Rosids.name, randomCitation());
    }

    @Override
    default CladeReference ghostEntity() {
        return CladeReference.of(TestCladesIdentifiers.Clades.Rosids.name, randomCitation());
    }

    @Override
    default CladeReference modifiedEntity(CladeReference original) {
        Observer.forClass(CladeReferenceRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.observable(original, "original"))
                .throwWhenInvalid();
        return CladeReference.of(original.id(), TestCladesIdentifiers.Clades.Anthophila.name, randomCitation());
    }

    @Test
    default void getByCladeNames_rejectsNull() {
        assertThatThrownBy(() -> repository().getByCladeNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("clades");
    }

    @Test
    default void getByCladeNames_rejectsNullElement() {
        Set<CladeName> clades = new HashSet<>();
        clades.add(TestCladesIdentifiers.Clades.Fabids.name);
        clades.add(null);
        assertThatThrownBy(() -> repository().getByCladeNames(clades))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("clades");
    }

    @Test
    default void getByCladeNames_returnsEmptyForNoClades() {
        assertThat(repository().getByCladeNames(Set.of())).isEmpty();
    }

    @Test
    default void getByCladeNames_returnsEmptyForACladeWithoutReferences() {
        assertThat(repository().getByCladeNames(Set.of(TestCladesIdentifiers.Clades.Rosids.name))).isEmpty();
    }

    @Test
    default void getByCladeNames_returnsTheCladesReferences() {
        assertThat(repository().getByCladeNames(Set.of(TestCladesIdentifiers.Clades.Fabids.name)))
                .extracting(CladeReference::id)
                .containsExactly(TestCladesIdentifiers.Clades.Fabids.References.ApgIv);
    }

    @Test
    default void getByCladeNames_partialMatch_returnsReferencesOfKnownCladesOnly() {
        assertThat(repository().getByCladeNames(Set.of(
                TestCladesIdentifiers.Clades.Fabids.name,
                TestCladesIdentifiers.Clades.Malvids.name,
                TestCladesIdentifiers.Clades.NotFound.name)))
                .extracting(CladeReference::id)
                .containsExactlyInAnyOrder(
                        TestCladesIdentifiers.Clades.Fabids.References.ApgIv,
                        TestCladesIdentifiers.Clades.Malvids.References.ApgIv);
    }

    @Test
    default void delete_rejectsNull() {
        assertThatThrownBy(() -> repository().delete(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("ids");
    }

    @Test
    default void delete_removesTheNamedReferencesOnly() {
        int deleted = repository().delete(Set.of(TestCladesIdentifiers.Clades.Fabids.References.ApgIv));

        assertThat(deleted).isEqualTo(1);
        assertThat(repository().getByName(TestCladesIdentifiers.Clades.Fabids.References.ApgIv)).isEmpty();
        assertThat(repository().getByName(TestCladesIdentifiers.Clades.Malvids.References.ApgIv)).isPresent();
    }

    @Test
    default void delete_unknownIdDeletesNothing() {
        assertThat(repository().delete(Set.of(TestCladesIdentifiers.Clades.NotFound.reference))).isZero();
    }

    @Test
    default void delete_emptySetDeletesNothing() {
        assertThat(repository().delete(Set.of())).isZero();
    }

    private static CitationName randomCitation() {
        return CitationName.of("ref-" + RandomValue.string().toLowerCase());
    }
}
