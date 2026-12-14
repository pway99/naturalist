package com.naturalist.ecology;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for one find of a stakeout: what came to its target, how, and how many. */
public final class StakeoutFindId extends EntityId {

    private StakeoutFindId(UUID value) {
        super(value);
    }

    public static StakeoutFindId of(UUID value) {
        return new StakeoutFindId(value);
    }

    public static StakeoutFindId create() {
        return new StakeoutFindId(EntityId.newUUID());
    }
}
