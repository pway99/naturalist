package com.naturalist.ecology.journal;

class EcologyPendingIdentificationRepositoryMockTest implements EcologyPendingIdentificationRepositoryTest {

    @Override
    public JournalRepository.PendingIdentificationRepository repository() {
        return new EcologyPendingIdentificationRepositoryMock(db);
    }
}
