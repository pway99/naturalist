package com.naturalist.photos;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/**
 * Surrogate UUIDv7 identity for a stored photo. It lives in {@code identifiers} so that the domains which show a photo
 * (the journal, zones, the organism pages) may hold it by value instead of a copy of its bytes (ADR-022, amended
 * 2026-12-14).
 */
public final class PhotoId extends EntityId {

    private PhotoId(UUID value) {
        super(value);
    }

    public static PhotoId of(UUID value) {
        return new PhotoId(value);
    }

    public static PhotoId create() {
        return new PhotoId(EntityId.newUUID());
    }
}
