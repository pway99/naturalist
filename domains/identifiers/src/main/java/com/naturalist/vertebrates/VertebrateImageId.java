package com.naturalist.vertebrates;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a {@code VertebrateImage}. */
public final class VertebrateImageId extends EntityId {

    private VertebrateImageId(UUID value) {
        super(value);
    }

    public static VertebrateImageId of(UUID value) {
        return new VertebrateImageId(value);
    }

    public static VertebrateImageId create() {
        return new VertebrateImageId(EntityId.newUUID());
    }
}
