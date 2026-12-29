package com.naturalist.vertebrates;

class VertebrateOrderRepositoryMockTest implements VertebrateOrderRepositoryTest {

    @Override
    public VertebrateRepository.OrderRepository repository() {
        return new VertebrateOrderRepositoryMock(db);
    }
}
