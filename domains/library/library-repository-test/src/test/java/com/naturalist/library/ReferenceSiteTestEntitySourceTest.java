package com.naturalist.library;

import com.naturalist.data.TestEntitySourceTest;

class ReferenceSiteTestEntitySourceTest
        extends TestEntitySourceTest<ReferenceSiteId, ReferenceSite, ReferenceSiteTestEntitySource> {

    /** The app ships with three sites: EOL, iNaturalist and Wikipedia. */
    @Override
    protected int minimumEntities() {
        return 3;
    }
}
