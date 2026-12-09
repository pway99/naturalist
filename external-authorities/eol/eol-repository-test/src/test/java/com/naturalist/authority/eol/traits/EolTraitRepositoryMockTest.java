package com.naturalist.authority.eol.traits;

class EolTraitRepositoryMockTest implements EolTraitRepositoryTest {
    @Override
    public EolTraitRepository.TraitRepository repository() {
        return new EolTraitRepositoryMock(db);
    }
}
