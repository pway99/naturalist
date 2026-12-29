package com.naturalist.vertebrates;

class VertebrateSpeciesRepositoryMockTest implements VertebrateSpeciesRepositoryTest {

    @Override
    public VertebrateRepository.SpeciesRepository repository() {
        return new VertebrateSpeciesRepositoryMock(db);
    }
}
