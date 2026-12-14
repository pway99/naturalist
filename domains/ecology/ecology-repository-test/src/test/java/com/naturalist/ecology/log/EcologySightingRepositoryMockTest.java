package com.naturalist.ecology.log;

class EcologySightingRepositoryMockTest implements EcologySightingRepositoryTest {

    @Override
    public LogRepository.SightingRepository repository() {
        return new EcologySightingRepositoryMock(db);
    }
}
