package com.naturalist.vertebrates;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a {@code ReptileBirth}: whether one reptile rank lays eggs or bears live young. */
public final class ReptileBirthId extends EntityId {

    private ReptileBirthId(UUID value) {
        super(value);
    }

    public static ReptileBirthId of(UUID value) {
        return new ReptileBirthId(value);
    }

    public static ReptileBirthId create() {
        return new ReptileBirthId(EntityId.newUUID());
    }
}
