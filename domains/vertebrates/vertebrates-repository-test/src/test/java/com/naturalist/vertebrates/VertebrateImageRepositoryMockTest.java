package com.naturalist.vertebrates;

import org.junit.jupiter.api.BeforeEach;

class VertebrateImageRepositoryMockTest implements VertebrateImageRepositoryTest {

    @BeforeEach
    void insertTheTestOnlyOnes() {
        VertebrateTestOnlyPhotos.images().forEach(db.getNamed(VertebrateImageTestEntitySource.class)::insert);
    }

    @Override
    public VertebrateRepository.ImageRepository repository() {
        return new VertebrateImageRepositoryMock(db);
    }
}
