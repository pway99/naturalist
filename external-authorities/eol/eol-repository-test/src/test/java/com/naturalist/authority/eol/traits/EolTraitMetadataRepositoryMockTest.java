package com.naturalist.authority.eol.traits;

class EolTraitMetadataRepositoryMockTest implements EolTraitMetadataRepositoryTest {
    @Override
    public EolTraitRepository.MetadataRepository repository() {
        return new EolTraitMetadataRepositoryMock(db);
    }
}
