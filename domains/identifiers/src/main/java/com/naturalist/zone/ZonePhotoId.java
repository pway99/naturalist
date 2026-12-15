package com.naturalist.zone;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a photo in a zone's gallery. */
public final class ZonePhotoId extends EntityId {

    private ZonePhotoId(UUID value) {
        super(value);
    }

    public static ZonePhotoId of(UUID value) {
        return new ZonePhotoId(value);
    }

    public static ZonePhotoId create() {
        return new ZonePhotoId(EntityId.newUUID());
    }
}
