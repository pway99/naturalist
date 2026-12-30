package com.naturalist.vertebrates;

class VertebrateFamilyRepositoryMockTest implements VertebrateFamilyRepositoryTest {

    @Override
    public VertebrateRepository.FamilyRepository repository() {
        return new VertebrateFamilyRepositoryMock(db);
    }
}
