package com.naturalist.ecology;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a stakeout: a timed watch of one target. */
public final class StakeoutId extends EntityId {

    private StakeoutId(UUID value) {
        super(value);
    }

    public static StakeoutId of(UUID value) {
        return new StakeoutId(value);
    }

    public static StakeoutId create() {
        return new StakeoutId(EntityId.newUUID());
    }
}
