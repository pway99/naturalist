package com.naturalist.ecology.journal;

import com.naturalist.data.TestEntitySourceTest;
import com.naturalist.ecology.StoryId;

class EcologyStoryTestEntitySourceTest
        extends TestEntitySourceTest<StoryId, Story, EcologyStoryTestEntitySource> {

    /** Three stories are the real set; the catalog is not padded to the default four. */
    @Override
    protected int minimumEntities() {
        return 3;
    }
}
