package com.naturalist.ecology;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for one identification request a naturalist submitted and a worker has yet to settle. */
public final class PendingIdentificationId extends EntityId {

    private PendingIdentificationId(UUID value) {
        super(value);
    }

    public static PendingIdentificationId of(UUID value) {
        return new PendingIdentificationId(value);
    }

    public static PendingIdentificationId create() {
        return new PendingIdentificationId(EntityId.newUUID());
    }
}
