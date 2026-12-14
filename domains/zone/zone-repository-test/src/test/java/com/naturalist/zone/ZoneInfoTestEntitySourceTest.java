package com.naturalist.zone;

import com.naturalist.data.TestEntitySourceTest;

class ZoneInfoTestEntitySourceTest
        extends TestEntitySourceTest<ZoneName, ZoneInfo, ZoneInfoTestEntitySource> {

    /** The garden has two zones, Box 1 and the back yard; padding the catalog to four would invent beds. */
    @Override
    protected int minimumEntities() {
        return 2;
    }
}
