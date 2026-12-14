package com.naturalist.ecology.log;

class EcologyWatchRepositoryMockTest implements EcologyWatchRepositoryTest {

    @Override
    public LogRepository.WatchRepository repository() {
        return new EcologyWatchRepositoryMock(db);
    }
}
