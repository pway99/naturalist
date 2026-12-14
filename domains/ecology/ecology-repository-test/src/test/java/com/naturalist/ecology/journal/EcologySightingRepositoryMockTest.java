package com.naturalist.ecology.journal;

class EcologySightingRepositoryMockTest implements EcologySightingRepositoryTest {

    @Override
    public JournalRepository.SightingRepository repository() {
        return new EcologySightingRepositoryMock(db);
    }
}
