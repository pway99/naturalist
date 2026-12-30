package com.naturalist.vertebrates;

class VertebrateGenusRepositoryMockTest implements VertebrateGenusRepositoryTest {

    @Override
    public VertebrateRepository.GenusRepository repository() {
        return new VertebrateGenusRepositoryMock(db);
    }
}
