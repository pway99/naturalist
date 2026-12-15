package com.naturalist.zone;

import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.MethodObserver;

import java.util.Optional;

/** The zone commands' one answer for a zone that is missing and a zone that is another naturalist's. */
final class ZoneOwnership {

    private ZoneOwnership() {
    }

    /**
     * The zone, once it is known to exist and to be the owner's; otherwise {@link NotZoneOwnerException}, which does
     * not say which. Each case is counted under its own name.
     */
    static ZoneInfo owned(MethodObserver methodObserver, Optional<ZoneInfo> found, NaturalistName owner) {
        methodObserver.arguments(i -> i
                .notNull(found, "found")
                .entityName(owner, "owner"))
                .throwWhenInvalid();
        methodObserver
                .state(s -> s.isPresent(found, "zoneFound"))
                .throwWhenInvalid(NotZoneOwnerException::new);
        ZoneInfo stored = found.get();
        methodObserver
                .state(s -> s.isTrue(owner.equals(stored.owner()), "ownedByCaller"))
                .throwWhenInvalid(NotZoneOwnerException::new);
        return stored;
    }
}
