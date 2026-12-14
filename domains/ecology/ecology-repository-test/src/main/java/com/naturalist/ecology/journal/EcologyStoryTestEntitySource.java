package com.naturalist.ecology.journal;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ecology.StoryId;

/**
 * Test data source for {@link Story}: two of Patrick's and one of Delia's, each linking sightings and stakeouts
 * of its own author. The links are hard references, as the rdbms keys make them: a write that links a sighting or
 * stakeout that does not exist is refused by the story repository, and deleting a linked entry removes it from
 * every story that links it (the rdbms cascade). Backing catalog: {@code ecology/journal/stories.json}.
 */
public class EcologyStoryTestEntitySource extends TestEntitySource<StoryId, Story> {

    public EcologyStoryTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("ecology/journal/stories.json");
    }
}
