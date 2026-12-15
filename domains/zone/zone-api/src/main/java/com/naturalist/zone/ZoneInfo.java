package com.naturalist.zone;

import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

public record ZoneInfo(
        ZoneId name,
        ZoneName title,
        ZoneType type
) implements NamedEntity<ZoneId> {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValue(title, "title");
    }
}
