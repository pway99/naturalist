package com.naturalist.vertebrates.bird;

class BirdNestingRepositoryMockTest implements BirdNestingRepositoryTest {

    @Override
    public BirdNestingRepository repository() {
        return new BirdNestingRepositoryMock(db);
    }
}
