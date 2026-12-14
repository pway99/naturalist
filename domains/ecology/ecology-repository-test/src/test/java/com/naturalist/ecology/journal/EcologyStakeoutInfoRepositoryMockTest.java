package com.naturalist.ecology.journal;

class EcologyStakeoutInfoRepositoryMockTest implements EcologyStakeoutInfoRepositoryTest {

    @Override
    public JournalRepository.StakeoutInfoRepository repository() {
        return new EcologyStakeoutInfoRepositoryMock(db);
    }
}
