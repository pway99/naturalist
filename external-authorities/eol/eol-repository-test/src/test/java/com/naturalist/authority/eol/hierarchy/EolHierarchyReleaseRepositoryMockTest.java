package com.naturalist.authority.eol.hierarchy;

class EolHierarchyReleaseRepositoryMockTest implements EolHierarchyReleaseRepositoryTest {
    @Override
    public EolHierarchyRepository.ReleaseRepository repository() {
        return new EolHierarchyReleaseRepositoryMock(db);
    }
}
