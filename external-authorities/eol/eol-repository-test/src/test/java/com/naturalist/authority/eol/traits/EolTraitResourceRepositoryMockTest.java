package com.naturalist.authority.eol.traits;

class EolTraitResourceRepositoryMockTest implements EolTraitResourceRepositoryTest {
    @Override
    public EolTraitRepository.ResourceRepository repository() {
        return new EolTraitResourceRepositoryMock(db);
    }
}
