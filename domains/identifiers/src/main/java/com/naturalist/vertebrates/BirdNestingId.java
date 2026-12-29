package com.naturalist.vertebrates;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a {@code BirdNesting}: how one bird rank nests and hatches. */
public final class BirdNestingId extends EntityId {

    private BirdNestingId(UUID value) {
        super(value);
    }

    public static BirdNestingId of(UUID value) {
        return new BirdNestingId(value);
    }

    public static BirdNestingId create() {
        return new BirdNestingId(EntityId.newUUID());
    }
}
