package com.naturalist.ecology;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a naturalist's story. */
public final class StoryId extends EntityId {

    private StoryId(UUID value) {
        super(value);
    }

    public static StoryId of(UUID value) {
        return new StoryId(value);
    }

    public static StoryId create() {
        return new StoryId(EntityId.newUUID());
    }
}
