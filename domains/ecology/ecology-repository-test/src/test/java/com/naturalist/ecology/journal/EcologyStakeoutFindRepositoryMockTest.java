package com.naturalist.ecology.journal;

class EcologyStakeoutFindRepositoryMockTest implements EcologyStakeoutFindRepositoryTest {

    @Override
    public JournalRepository.StakeoutFindRepository repository() {
        return new EcologyStakeoutFindRepositoryMock(db);
    }
}
