package com.naturalist.authority.eol.traits;

class EolTermRepositoryMockTest implements EolTermRepositoryTest {
    @Override
    public EolTraitRepository.TermRepository repository() {
        return new EolTermRepositoryMock(db);
    }
}
