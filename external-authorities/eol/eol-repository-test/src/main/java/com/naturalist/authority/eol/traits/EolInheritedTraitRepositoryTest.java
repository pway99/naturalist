package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link EolTraitRepository.InheritedTraitRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002). An inherited link's name is its parts, so nothing of
 * it can change: the modified entity is the original.
 */
interface EolInheritedTraitRepositoryTest extends EntityRepositoryTest<EolInheritedTraitName, EolInheritedTrait> {

    @Override
    EolTraitRepository.InheritedTraitRepository repository();

    @Override
    default TestEntitySource<EolInheritedTraitName, EolInheritedTrait> source() {
        return db.getNamed(EolInheritedTraitTestEntitySource.class);
    }

    @Override
    default EolInheritedTraitName notFoundName() {
        return TestEolTraitIdentifiers.InheritedTraits.NotFound.name;
    }

    @Override
    default List<EolInheritedTraitName> knownEntityNames() {
        return List.of(
                TestEolTraitIdentifiers.InheritedTraits.ApisDevelopmentalMode.name,
                TestEolTraitIdentifiers.InheritedTraits.AraneaeCellularity.name);
    }

    @Override
    default EolInheritedTrait newEntity() {
        // Bombus inherits Endopterygota's developmental mode: a link the sample does not hold.
        return link(EolPageId.of("1048035"));
    }

    @Override
    default EolInheritedTrait ghostEntity() {
        return link(EolPageId.of("999999998"));
    }

    private static EolInheritedTrait link(EolPageId page) {
        EolTraitName trait = TestEolTraitIdentifiers.Traits.EndopterygotaDevelopmentalMode.name;
        return new EolInheritedTrait(EolInheritedTraitName.of(page, trait), page, trait);
    }

    @Override
    default EolInheritedTrait modifiedEntity(EolInheritedTrait original) {
        Observer.forClass(EolInheritedTraitRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return original;
    }

    @Test
    default void getByPage_danaus_returnsFourLinksByTraitName() {
        List<EolInheritedTrait> links = repository().getByPage(TestEolTraitIdentifiers.Pages.DanausPlexippus);

        assertThat(links).extracting(EolInheritedTrait::trait).containsExactly(
                EolTraitName.of("r1118-pk204111246"),
                EolTraitName.of("r1194-pk287629543"),
                EolTraitName.of("r1216-pk289515126"),
                EolTraitName.of("r1216-pk289515805"));
        assertThat(links).extracting(EolInheritedTrait::page).containsOnly(TestEolTraitIdentifiers.Pages.DanausPlexippus);
    }

    @Test
    default void getByPage_metazoa_isEmpty() {
        // Metazoa's record is inherited by other pages; nothing is inherited by Metazoa itself.
        assertThat(repository().getByPage(TestEolTraitIdentifiers.Pages.Metazoa)).isEmpty();
    }

    @Test
    default void getByPages_rejectsNull() {
        assertThatThrownBy(() -> repository().getByPages(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pages");
    }

    @Test
    default void getByPages_empty_isEmpty() {
        assertThat(repository().getByPages(Set.of())).isEmpty();
    }

    @Test
    default void getByPages_twoPages_areAnsweredTogetherAsEachIsAlone() {
        Map<EolPageId, List<EolInheritedTrait>> links = repository().getByPages(Set.of(
                TestEolTraitIdentifiers.Pages.DanausPlexippus, TestEolTraitIdentifiers.Pages.Metazoa));

        assertThat(links).containsOnlyKeys(TestEolTraitIdentifiers.Pages.DanausPlexippus,
                TestEolTraitIdentifiers.Pages.Metazoa);
        assertThat(links.get(TestEolTraitIdentifiers.Pages.DanausPlexippus))
                .isEqualTo(repository().getByPage(TestEolTraitIdentifiers.Pages.DanausPlexippus))
                .hasSize(4);
        assertThat(links.get(TestEolTraitIdentifiers.Pages.Metazoa)).isEmpty();
    }

    @Test
    default void getByPage_rejectsNull() {
        assertThatThrownBy(() -> repository().getByPage(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("page");
    }
}
