package com.naturalist.soil;

import com.naturalist.data.EntityQuery;
import com.naturalist.zone.ZoneName;

import java.util.Set;

/**
 * Read port for {@link SoilProfileInfo} — the aggregate root's identity and spatial anchor.
 * Inherits {@code getByName}, {@code findByNameSet}, {@code findPage} from {@link EntityQuery}.
 */
public interface SoilProfileInfoQuery
        extends EntityQuery<SoilProfileName, SoilProfileInfo, SoilProfileInfoCollection> {

    /**
     * The soil profiles anchored to any of the given zones, zone-level and sub-zone-scoped alike, in
     * one repository read. A zone with no profile contributes nothing.
     */
    SoilProfileInfoCollection forZones(Set<ZoneName> zones);
}
