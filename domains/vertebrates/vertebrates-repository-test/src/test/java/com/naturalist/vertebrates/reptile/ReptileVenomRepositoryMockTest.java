package com.naturalist.vertebrates.reptile;

class ReptileVenomRepositoryMockTest implements ReptileVenomRepositoryTest {

    @Override
    public ReptileRepository.VenomRepository repository() {
        return new ReptileVenomRepositoryMock(db);
    }
}
