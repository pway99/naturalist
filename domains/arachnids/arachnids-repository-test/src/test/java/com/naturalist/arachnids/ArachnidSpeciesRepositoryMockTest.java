package com.naturalist.arachnids;

class ArachnidSpeciesRepositoryMockTest implements ArachnidSpeciesRepositoryTest {
    @Override
    public ArachnidRepository.SpeciesRepository repository() {
        return new ArachnidSpeciesRepositoryMock(db);
    }
}
