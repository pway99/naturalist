package com.naturalist.ecology.log;

class EcologySightingPhotoRepositoryMockTest implements EcologySightingPhotoRepositoryTest {

    @Override
    public LogRepository.SightingPhotoRepository repository() {
        return new EcologySightingPhotoRepositoryMock(db);
    }
}
