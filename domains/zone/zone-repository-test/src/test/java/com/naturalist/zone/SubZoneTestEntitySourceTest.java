package com.naturalist.zone;

import com.naturalist.data.TestEntitySourceTest;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;

class SubZoneTestEntitySourceTest
        extends TestEntitySourceTest<SubZoneName, SubZone, SubZoneTestEntitySource> {

    /** The back yard has three crop rows (north, center, south); the other zone has none. */
    @Override
    protected int minimumEntities() {
        return 3;
    }
}
