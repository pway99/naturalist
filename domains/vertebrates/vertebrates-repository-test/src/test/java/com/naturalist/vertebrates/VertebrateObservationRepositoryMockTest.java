package com.naturalist.vertebrates;

import org.junit.jupiter.api.BeforeEach;

class VertebrateObservationRepositoryMockTest implements VertebrateObservationRepositoryTest {

    @BeforeEach
    void insertTheTestOnlyOnes() {
        VertebrateTestOnlyPhotos.observations().forEach(db.getNamed(VertebrateObservationTestEntitySource.class)::insert);
    }

    @Override
    public VertebrateRepository.ObservationRepository repository() {
        return new VertebrateObservationRepositoryMock(db);
    }
}
