package com.naturalist.ecology;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a timed watch. */
public final class WatchId extends EntityId {

    private WatchId(UUID value) {
        super(value);
    }

    public static WatchId of(UUID value) {
        return new WatchId(value);
    }

    public static WatchId create() {
        return new WatchId(EntityId.newUUID());
    }
}
