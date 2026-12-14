package com.naturalist.ecology;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a photo attached to a sighting. */
public final class SightingPhotoId extends EntityId {

    private SightingPhotoId(UUID value) {
        super(value);
    }

    public static SightingPhotoId of(UUID value) {
        return new SightingPhotoId(value);
    }

    public static SightingPhotoId create() {
        return new SightingPhotoId(EntityId.newUUID());
    }
}
