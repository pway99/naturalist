package com.naturalist.zone;

import com.naturalist.naturalist.NaturalistName;
import com.naturalist.data.EntityQuery;
import com.naturalist.zone.ZoneEntityCollections.SubZoneCollection;
import com.naturalist.zone.ZoneEntityCollections.ZoneInfoCollection;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;

import java.util.Set;

/**
 * Namespace query for the zone bounded context — the single entry point for reading the catalogue of
 * zones and their sub-zones.
 *
 * <pre>{@code
 * zoneQuery.info().all();                          // every zone
 * zoneQuery.subZones().forZones(Set.of(zone));     // their sub-zones, in one read
 * }</pre>
 */
public interface ZoneQuery {

    InfoQuery info();

    SubZoneQuery subZones();

    interface InfoQuery extends EntityQuery<ZoneId, ZoneInfo, ZoneInfoCollection> {

        /** Every zone. Input-bounded: a garden has a handful of zones. */
        ZoneInfoCollection all();

        /** The zones the naturalist owns or that are shared with everyone. Input-bounded: not paged. */
        ZoneInfoCollection visibleTo(NaturalistName naturalist);
    }

    interface SubZoneQuery extends EntityQuery<SubZoneName, SubZone, SubZoneCollection> {

        /** The sub-zones of any of the given zones, in one repository read. */
        SubZoneCollection forZones(Set<ZoneId> zones);
    }
}
