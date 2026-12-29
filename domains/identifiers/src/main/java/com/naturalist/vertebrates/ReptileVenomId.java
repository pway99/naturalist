package com.naturalist.vertebrates;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a {@code ReptileVenom}: whether one reptile rank is venomous. */
public final class ReptileVenomId extends EntityId {

    private ReptileVenomId(UUID value) {
        super(value);
    }

    public static ReptileVenomId of(UUID value) {
        return new ReptileVenomId(value);
    }

    public static ReptileVenomId create() {
        return new ReptileVenomId(EntityId.newUUID());
    }
}
