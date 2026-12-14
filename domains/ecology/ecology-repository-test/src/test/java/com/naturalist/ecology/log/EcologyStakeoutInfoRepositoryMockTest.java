package com.naturalist.ecology.log;

class EcologyStakeoutInfoRepositoryMockTest implements EcologyStakeoutInfoRepositoryTest {

    @Override
    public LogRepository.StakeoutInfoRepository repository() {
        return new EcologyStakeoutInfoRepositoryMock(db);
    }
}
