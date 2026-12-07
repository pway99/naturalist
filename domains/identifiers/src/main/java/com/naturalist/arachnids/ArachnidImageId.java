package com.naturalist.arachnids;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a {@code ArachnidImage}. */
public final class ArachnidImageId extends EntityId {

    private ArachnidImageId(UUID value) {
        super(value);
    }

    public static ArachnidImageId of(UUID value) {
        return new ArachnidImageId(value);
    }

    public static ArachnidImageId create() {
        return new ArachnidImageId(EntityId.newUUID());
    }
}
