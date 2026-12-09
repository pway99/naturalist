package com.naturalist.authority.eol.traits;

class EolInheritedTraitRepositoryMockTest implements EolInheritedTraitRepositoryTest {
    @Override
    public EolTraitRepository.InheritedTraitRepository repository() {
        return new EolInheritedTraitRepositoryMock(db);
    }
}
