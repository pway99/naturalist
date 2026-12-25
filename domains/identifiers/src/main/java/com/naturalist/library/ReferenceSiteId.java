package com.naturalist.library;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

public final class ReferenceSiteId extends EntityId {
    private ReferenceSiteId(UUID value) {
        super(value);
    }

    public static ReferenceSiteId of(UUID value) {
        return new ReferenceSiteId(value);
    }

    public static ReferenceSiteId create() {
        return new ReferenceSiteId(EntityId.newUUID());
    }
}
