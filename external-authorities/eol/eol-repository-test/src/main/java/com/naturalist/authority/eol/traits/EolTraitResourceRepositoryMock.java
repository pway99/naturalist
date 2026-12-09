package com.naturalist.authority.eol.traits;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

@MockDomainService
class EolTraitResourceRepositoryMock
        extends AbstractTestEntityRepository<EolResourceName, EolResource, EolTraitResourceTestEntitySource>
        implements EolTraitRepository.ResourceRepository {

    EolTraitResourceRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }
}
