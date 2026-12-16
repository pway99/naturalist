package com.naturalist.photos;

class PhotoRepositoryMockTest implements PhotoRepositoryTest {

    @Override
    public PhotoRepository repository() {
        return new PhotoRepositoryMock(db);
    }
}
