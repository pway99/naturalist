package com.naturalist.ecology.journal;

class EcologyStoryRepositoryMockTest implements EcologyStoryRepositoryTest {

    @Override
    public JournalRepository.StoryRepository repository() {
        return new EcologyStoryRepositoryMock(db);
    }
}
