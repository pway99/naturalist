package com.naturalist.ecology.log;

class EcologyStoryRepositoryMockTest implements EcologyStoryRepositoryTest {

    @Override
    public LogRepository.StoryRepository repository() {
        return new EcologyStoryRepositoryMock(db);
    }
}
