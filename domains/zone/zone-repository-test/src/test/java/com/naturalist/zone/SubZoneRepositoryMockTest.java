package com.naturalist.zone;

class SubZoneRepositoryMockTest implements SubZoneRepositoryTest {

    @Override
    public ZoneRepository.SubZoneRepository repository() {
        return new SubZoneRepositoryMock(db);
    }
}
