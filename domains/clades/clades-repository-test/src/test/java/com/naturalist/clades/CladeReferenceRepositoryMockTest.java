package com.naturalist.clades;

class CladeReferenceRepositoryMockTest implements CladeReferenceRepositoryTest {
    @Override
    public CladeRepository.ReferenceRepository repository() {
        return new CladeReferenceRepositoryMock(db);
    }
}
