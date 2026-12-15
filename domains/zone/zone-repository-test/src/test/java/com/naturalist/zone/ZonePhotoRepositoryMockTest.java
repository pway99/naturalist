package com.naturalist.zone;

class ZonePhotoRepositoryMockTest implements ZonePhotoRepositoryTest {

    @Override
    public ZoneRepository.PhotoRepository repository() {
        return new ZonePhotoRepositoryMock(db);
    }
}
