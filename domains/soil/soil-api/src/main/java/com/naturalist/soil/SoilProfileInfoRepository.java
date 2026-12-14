package com.naturalist.soil;

import com.naturalist.data.EntityRepository;
import com.naturalist.zone.ZoneName;

import java.util.List;
import java.util.Set;

/**
 * Repository port for {@link SoilProfileInfo}, the root entity of the {@link SoilProfile}
 * aggregate. Package-private (ADR-020); cross-domain access goes through the public
 * {@code SoilProfileQuery}.
 */
interface SoilProfileInfoRepository extends EntityRepository<SoilProfileName, SoilProfileInfo> {

    /** The profiles anchored to any of the given zones, in one read. */
    List<SoilProfileInfo> getByZoneNames(Set<ZoneName> zoneNames);
}
