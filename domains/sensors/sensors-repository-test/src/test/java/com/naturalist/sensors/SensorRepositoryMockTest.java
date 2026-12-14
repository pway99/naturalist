package com.naturalist.sensors;

class SensorRepositoryMockTest implements SensorEntityRepositoryTest {

    @Override
    public SensorsRepository.SensorRepository repository() {
        return new SensorRepositoryMock(db);
    }
}
