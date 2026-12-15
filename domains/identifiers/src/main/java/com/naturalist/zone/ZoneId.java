package com.naturalist.zone;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/**
 * Surrogate UUIDv7 identity for a zone. It lives in {@code identifiers} so that the domains which place something in a
 * zone (garden, soil, sensors, weather, ecology) may hold it by value (ADR-022, amended 2026-12-14).
 */
public final class ZoneId extends EntityId {

    private ZoneId(UUID value) {
        super(value);
    }

    public static ZoneId of(UUID value) {
        return new ZoneId(value);
    }

    public static ZoneId create() {
        return new ZoneId(EntityId.newUUID());
    }
}
