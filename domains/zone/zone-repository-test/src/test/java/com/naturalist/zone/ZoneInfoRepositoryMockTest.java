package com.naturalist.zone;

class ZoneInfoRepositoryMockTest implements ZoneInfoRepositoryTest {

    @Override
    public ZoneRepository.InfoRepository repository() {
        return new ZoneInfoRepositoryMock(db);
    }
}
