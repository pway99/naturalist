package com.naturalist.authority.eol.traits;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

@MockDomainService
class EolInheritedTraitRepositoryMock
        extends AbstractTestEntityRepository<EolInheritedTraitName, EolInheritedTrait, EolInheritedTraitTestEntitySource>
        implements EolTraitRepository.InheritedTraitRepository {

    EolInheritedTraitRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }
}
