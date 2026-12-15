package com.naturalist.ecology.journal;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneQuery;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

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

    /**
     * A zone the viewer cannot see answers like one that does not exist: the same count, the same refusal.
     * {@code keptZone} is the entry's stored zone on an update (null for a new entry); naming it again needs only
     * that it exists, so an entry can be saved after its zone stopped being shared.
     *
     * @throws UnknownZoneException when the zone is unknown or not visible to the viewer, or the sub-zone is not in
     *                              the zone
     */
    void require(MethodObserver methodObserver, NaturalistName viewer, @Nullable ZoneId zone,
                 @Nullable SubZoneName subZone, @Nullable ZoneId keptZone) {
        methodObserver.arguments(i -> i
                .entityName(viewer, "viewer"))
                .throwWhenInvalid();
        // a stored zone that is not well formed is counted and answers as not visible
        Predicate<ZoneInfo> wellFormed = methodObserver.validState(Level.WARN, (s, info) -> s
                .namedEntity(info, "zoneInfo"));
        boolean known = zone == null || zoneQuery.info().getByName(zone)
                .filter(info -> zone.equals(keptZone) || (wellFormed.test(info) && info.visibleTo(viewer)))
                .isPresent();
        Optional<SubZone> found = subZone == null ? Optional.empty() : zoneQuery.subZones().getByName(subZone);
        boolean inZone = found.isPresent()
                && !methodObserver.state(s -> s.namedEntity(found.get(), "subZone")).observe(Level.WARN).isNotValid()
                && Objects.equals(zone, found.get().parentZone());
        methodObserver
                .state(s -> s
                        .when(zone != null, c -> c.isTrue(known, "zoneExists"))
                        .when(subZone != null, c -> c.isTrue(inZone, "subZoneInZone")))
                .throwWhenInvalid(UnknownZoneException::new);
    }
}
