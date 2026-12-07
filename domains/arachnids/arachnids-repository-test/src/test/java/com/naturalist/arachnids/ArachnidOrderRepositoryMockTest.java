package com.naturalist.arachnids;

class ArachnidOrderRepositoryMockTest implements ArachnidOrderRepositoryTest {
    @Override
    public ArachnidRepository.OrderRepository repository() {
        return new ArachnidOrderRepositoryMock(db);
    }
}
