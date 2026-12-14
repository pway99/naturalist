package com.naturalist.ecology;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a naturalist's sighting. */
public final class SightingId extends EntityId {

    private SightingId(UUID value) {
        super(value);
    }

    public static SightingId of(UUID value) {
        return new SightingId(value);
    }

    public static SightingId create() {
        return new SightingId(EntityId.newUUID());
    }
}
