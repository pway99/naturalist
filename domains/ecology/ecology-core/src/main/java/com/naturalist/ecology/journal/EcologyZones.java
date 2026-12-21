package com.naturalist.ecology.journal;

import com.naturalist.ddd.ValueObject;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneQuery;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Answers whether the place an entry names is one the garden has: the zone exists and the viewer may name it, and the
 * sub-zone belongs to it. Each command refuses what it is answered itself, as {@code zoneExists} and
 * {@code subZoneInZone}, with {@link UnknownZoneException}.
 */
@DomainService
class EcologyZones {

    private static final Observer observer = Observer.forClass(EcologyZones.class);

    private final ZoneQuery zoneQuery;

    EcologyZones(ZoneQuery zoneQuery) {
        this.zoneQuery = Objects.requireNonNull(zoneQuery, "zoneQuery");
    }

    /**
     * Where the place stands. A zone the viewer cannot see answers like one that does not exist. {@code keptZone} is
     * the entry's stored zone on an update (null for a new entry); naming it again needs only that it exists, so an
     * entry can be saved after its zone stopped being shared. A stored zone or sub-zone that is not well formed is
     * counted here and answers as unknown.
     */
    Place place(NaturalistName viewer, @Nullable ZoneId zone, @Nullable SubZoneName subZone,
                @Nullable ZoneId keptZone) {
        MethodObserver methodObserver = observer.forMethod("place");
        methodObserver.arguments(i -> i
                .entityName(viewer, "viewer")
                .entityIdOrNull(zone, "zone")
                .entityNameOrNull(subZone, "subZone")
                .entityIdOrNull(keptZone, "keptZone"))
                .throwWhenInvalid();
        Predicate<ZoneInfo> wellFormed = methodObserver.validState(Level.WARN, (s, info) -> s
                .namedEntity(info, "zoneInfo"));
        boolean known = zone == null || zoneQuery.info().getByName(zone)
                .filter(info -> zone.equals(keptZone) || (wellFormed.test(info) && info.visibleTo(viewer)))
                .isPresent();
        Optional<SubZone> found = subZone == null ? Optional.empty() : zoneQuery.subZones().getByName(subZone);
        boolean inZone = found.isPresent()
                && !methodObserver.state(s -> s.namedEntity(found.get(), "storedSubZone")).observe(Level.WARN)
                .isNotValid()
                && Objects.equals(zone, found.get().parentZone());
        return new Place(known, inZone);
    }

    /** Whether the zone is known to the viewer (true when none is named), and whether the sub-zone is in it. */
    record Place(Boolean zoneKnown, Boolean subZoneInZone) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notNull(zoneKnown, "zoneKnown")
                    .notNull(subZoneInZone, "subZoneInZone");
        }
    }
}
