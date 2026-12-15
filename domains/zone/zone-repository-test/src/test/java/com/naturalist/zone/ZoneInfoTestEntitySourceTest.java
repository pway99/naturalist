package com.naturalist.zone;

import com.naturalist.data.TestEntitySourceTest;

class ZoneInfoTestEntitySourceTest
        extends TestEntitySourceTest<ZoneId, ZoneInfo, ZoneInfoTestEntitySource> {

    /** Box 1, the back yard and Delia's pond; padding the catalog would invent beds. */
    @Override
    protected int minimumEntities() {
        return 3;
    }
}
