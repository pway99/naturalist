package com.naturalist.vertebrates;

class VertebrateDietRepositoryMockTest implements VertebrateDietRepositoryTest {

    @Override
    public VertebrateRepository.DietRepository repository() {
        return new VertebrateDietRepositoryMock(db);
    }
}
