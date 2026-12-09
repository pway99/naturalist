package com.naturalist.authority.eol.traits;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

@MockDomainService
class EolTraitMetadataRepositoryMock
        extends AbstractTestEntityRepository<EolMetadataName, EolTraitMetadata, EolTraitMetadataTestEntitySource>
        implements EolTraitRepository.MetadataRepository {

    EolTraitMetadataRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }
}
