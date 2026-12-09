package com.naturalist.clades;

class CladeInfoRepositoryMockTest implements CladeInfoRepositoryTest {
    @Override
    public CladeRepository.InfoRepository repository() {
        return new CladeInfoRepositoryMock(db);
    }
}
