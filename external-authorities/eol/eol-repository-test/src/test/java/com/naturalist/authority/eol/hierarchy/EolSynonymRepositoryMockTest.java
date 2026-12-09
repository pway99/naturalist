package com.naturalist.authority.eol.hierarchy;

class EolSynonymRepositoryMockTest implements EolSynonymRepositoryTest {
    @Override
    public EolHierarchyRepository.SynonymRepository repository() {
        return new EolSynonymRepositoryMock(db);
    }
}
