package com.naturalist.authority.eol.traits;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

@MockDomainService
class EolTermRepositoryMock
        extends AbstractTestEntityRepository<EolTermName, EolTerm, EolTermTestEntitySource>
        implements EolTraitRepository.TermRepository {

    EolTermRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }
}
