package com.naturalist.zone;

import com.naturalist.ddd.Entity;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.function.Consumer;

/**
 * A zone: its id, name and type, the naturalist who owns it and the level it is shared at. A name is unique per owner.
 */
public record ZoneInfo(
        ZoneId id,
        ZoneName name,
        ZoneType type,
        NaturalistName owner,
        ZoneSharing sharing
) implements Entity<ZoneId> {

    private static final Observer observer = Observer.forClass(ZoneInfo.class);

    /**
     * True for the owner, and for anyone when the zone is shared with everyone. Reads the owner and the sharing: a
     * missing one is refused here, since the zone's full rules are its {@link #invariants()}' job.
     */
    public boolean visibleTo(NaturalistName naturalist) {
        MethodObserver methodObserver = observer.forMethod("visibleTo");
        methodObserver.arguments(i -> i
                .entityName(naturalist, "naturalist"))
                .throwWhenInvalid();
        methodObserver.state(s -> s
                .notNull(owner, "owner")
                .notNull(sharing, "sharing"))
                .throwWhenInvalid();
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
