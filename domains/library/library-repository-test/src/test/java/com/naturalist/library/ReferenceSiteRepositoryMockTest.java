package com.naturalist.library;

class ReferenceSiteRepositoryMockTest implements ReferenceSiteEntityRepositoryTest {

    @Override
    public ReferenceSiteRepository repository() {
        return new ReferenceSiteRepositoryMock(db);
    }
}
