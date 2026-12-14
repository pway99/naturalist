package com.naturalist.zone;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

/**
 * Test data source for {@link ZoneInfo} — the two beds the garden plants and soil samples: the in-ground
 * back yard bed and the raised Box 1. Backing catalog: {@code zone/zone-info.json}.
 */
public class ZoneInfoTestEntitySource extends TestEntitySource<ZoneName, ZoneInfo> {

    public ZoneInfoTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("zone/zone-info.json");
    }
}
