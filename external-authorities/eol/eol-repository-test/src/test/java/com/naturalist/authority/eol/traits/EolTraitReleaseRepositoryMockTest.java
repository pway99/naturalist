package com.naturalist.authority.eol.traits;

class EolTraitReleaseRepositoryMockTest implements EolTraitReleaseRepositoryTest {
    @Override
    public EolTraitRepository.ReleaseRepository repository() {
        return new EolTraitReleaseRepositoryMock(db);
    }
}
