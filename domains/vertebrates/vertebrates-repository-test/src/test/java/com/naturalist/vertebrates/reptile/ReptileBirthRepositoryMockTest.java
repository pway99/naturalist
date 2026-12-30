package com.naturalist.vertebrates.reptile;

class ReptileBirthRepositoryMockTest implements ReptileBirthRepositoryTest {

    @Override
    public ReptileRepository.BirthRepository repository() {
        return new ReptileBirthRepositoryMock(db);
    }
}
