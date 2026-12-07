package com.naturalist.arachnids;

class ArachnidGenusRepositoryMockTest implements ArachnidGenusRepositoryTest {
    @Override
    public ArachnidRepository.GenusRepository repository() {
        return new ArachnidGenusRepositoryMock(db);
    }
}
