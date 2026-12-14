package com.naturalist.ecology.journal;

class EcologySightingPhotoRepositoryMockTest implements EcologySightingPhotoRepositoryTest {

    @Override
    public JournalRepository.SightingPhotoRepository repository() {
        return new EcologySightingPhotoRepositoryMock(db);
    }
}
