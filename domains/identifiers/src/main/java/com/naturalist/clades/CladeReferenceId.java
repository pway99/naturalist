package com.naturalist.clades;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** The surrogate key of one citation recognising a clade. */
public final class CladeReferenceId extends EntityId {
    private CladeReferenceId(UUID value) {
        super(value);
    }

    public static CladeReferenceId of(UUID value) {
        return new CladeReferenceId(value);
    }

    public static CladeReferenceId create() {
        return new CladeReferenceId(EntityId.newUUID());
    }
}
