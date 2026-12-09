package com.naturalist.authority.eol.hierarchy;

class EolTaxonRepositoryMockTest implements EolTaxonRepositoryTest {
    @Override
    public EolHierarchyRepository.TaxonRepository repository() {
        return new EolTaxonRepositoryMock(db);
    }
}
