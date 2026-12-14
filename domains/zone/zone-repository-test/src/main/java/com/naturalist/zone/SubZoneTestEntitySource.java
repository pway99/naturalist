package com.naturalist.zone;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;

import java.util.List;

/**
 * Test data source for {@link SubZone} — the back yard's three crop rows, the sub-zones every planting
 * already names. The rows share the one composite soil sample of the {@code backyard} profile, so none
 * carries a {@code soilProfileName} of its own. Backing catalog: {@code zone/sub-zones.json}.
 */
public class SubZoneTestEntitySource extends TestEntitySource<SubZoneName, SubZone> {

    public SubZoneTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("zone/sub-zones.json");
    }

    @Override
    protected List<ForeignKeyConstraint<SubZone, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "parentZoneName",
                SubZone::parentZoneName,
                ZoneInfoTestEntitySource.class));
    }
}
