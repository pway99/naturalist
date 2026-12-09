package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.observability.Observer;

import java.util.List;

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
}
