package com.naturalist.vertebrates;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a {@code VertebrateActivity}: when one rank is active. */
public final class VertebrateActivityId extends EntityId {

    private VertebrateActivityId(UUID value) {
        super(value);
    }

    public static VertebrateActivityId of(UUID value) {
        return new VertebrateActivityId(value);
    }

    public static VertebrateActivityId create() {
        return new VertebrateActivityId(EntityId.newUUID());
    }
}
