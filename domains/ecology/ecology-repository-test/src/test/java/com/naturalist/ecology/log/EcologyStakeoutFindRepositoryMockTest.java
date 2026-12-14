package com.naturalist.ecology.log;

class EcologyStakeoutFindRepositoryMockTest implements EcologyStakeoutFindRepositoryTest {

    @Override
    public LogRepository.StakeoutFindRepository repository() {
        return new EcologyStakeoutFindRepositoryMock(db);
    }
}
