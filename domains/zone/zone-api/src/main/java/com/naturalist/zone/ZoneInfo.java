package com.naturalist.zone;

import com.naturalist.ddd.Entity;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

public record ZoneInfo(
        ZoneId id,
        ZoneName name,
        ZoneType type
) implements Entity<ZoneId> {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .namedValue(name, "name");
    }
}
