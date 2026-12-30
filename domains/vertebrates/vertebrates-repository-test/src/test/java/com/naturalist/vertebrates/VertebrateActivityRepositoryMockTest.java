package com.naturalist.vertebrates;

class VertebrateActivityRepositoryMockTest implements VertebrateActivityRepositoryTest {

    @Override
    public VertebrateRepository.ActivityRepository repository() {
        return new VertebrateActivityRepositoryMock(db);
    }
}
