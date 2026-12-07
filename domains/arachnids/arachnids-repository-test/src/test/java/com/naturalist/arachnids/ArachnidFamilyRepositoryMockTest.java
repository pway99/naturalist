package com.naturalist.arachnids;

class ArachnidFamilyRepositoryMockTest implements ArachnidFamilyRepositoryTest {
    @Override
    public ArachnidRepository.FamilyRepository repository() {
        return new ArachnidFamilyRepositoryMock(db);
    }
}
