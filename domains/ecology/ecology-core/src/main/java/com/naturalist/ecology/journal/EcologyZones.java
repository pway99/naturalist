package com.naturalist.ecology.journal;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.ZoneQuery;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;

/**
 * Checks that the place an entry names is one the garden has: the zone exists, and the sub-zone belongs to it.
 * The refusals are counted under the calling command's own scope, as {@code zoneExists} and
 * {@code subZoneInZone}.
 */
@DomainService
class EcologyZones {

    private final ZoneQuery zoneQuery;

    EcologyZones(ZoneQuery zoneQuery) {
        this.zoneQuery = Objects.requireNonNull(zoneQuery, "zoneQuery");
    }

    /** @throws UnknownZoneException when the zone is unknown, or the sub-zone is not in the zone */
    void require(MethodObserver methodObserver, @Nullable ZoneName zone, @Nullable SubZoneName subZone) {
        boolean known = zone == null || zoneQuery.info().getByName(zone).isPresent();
        Optional<SubZone> found = subZone == null ? Optional.empty() : zoneQuery.subZones().getByName(subZone);
        boolean inZone = found.isPresent()
                && !methodObserver.state(s -> s.namedEntity(found.get(), "subZone")).observe(Level.WARN).isNotValid()
                && Objects.equals(zone, found.get().parentZoneName());
        methodObserver
                .state(s -> s
                        .when(zone != null, c -> c.isTrue(known, "zoneExists"))
                        .when(subZone != null, c -> c.isTrue(inZone, "subZoneInZone")))
                .throwWhenInvalid(UnknownZoneException::new);
    }
}
