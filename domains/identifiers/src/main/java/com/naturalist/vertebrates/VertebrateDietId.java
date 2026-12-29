package com.naturalist.vertebrates;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a {@code VertebrateDiet}: what one rank eats. */
public final class VertebrateDietId extends EntityId {

    private VertebrateDietId(UUID value) {
        super(value);
    }

    public static VertebrateDietId of(UUID value) {
        return new VertebrateDietId(value);
    }

    public static VertebrateDietId create() {
        return new VertebrateDietId(EntityId.newUUID());
    }
}
