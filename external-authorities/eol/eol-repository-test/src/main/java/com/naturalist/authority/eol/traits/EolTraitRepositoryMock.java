package com.naturalist.authority.eol.traits;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

@MockDomainService
class EolTraitRepositoryMock
        extends AbstractTestEntityRepository<EolTraitName, EolTrait, EolTraitTestEntitySource>
        implements EolTraitRepository.TraitRepository {

    EolTraitRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }
}
