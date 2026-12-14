package com.naturalist.sensors;

class SensorReadingRepositoryMockTest implements SensorReadingEntityRepositoryTest {

    @Override
    public SensorsRepository.ReadingRepository repository() {
        return new SensorReadingRepositoryMock(db);
    }
}
