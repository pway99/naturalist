package com.naturalist.zone;

import com.naturalist.ddd.Entity;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * A zone: its id, title and type, the naturalist who owns it and the level it is shared at. A title is unique per owner.
 */
public record ZoneInfo(
        ZoneId id,
        ZoneName name,
        ZoneType type,
        NaturalistName owner,
        ZoneSharing sharing
) implements Entity<ZoneId> {

    /** True for the owner, and for anyone when the zone is shared with everyone. */
    public boolean visibleTo(NaturalistName naturalist) {
        return sharing == ZoneSharing.EVERYONE || owner.equals(naturalist);
    }

    public ZoneInfo withName(ZoneName name) {
        return new ZoneInfo(id, name, type, owner, sharing);
    }

    public ZoneInfo withType(ZoneType type) {
        return new ZoneInfo(id, name, type, owner, sharing);
    }

    public ZoneInfo withSharing(ZoneSharing sharing) {
        return new ZoneInfo(id, name, type, owner, sharing);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .namedValue(name, "name")
                .notNull(type, "type")
                .entityName(owner, "owner")
                .notNull(sharing, "sharing");
    }
}
