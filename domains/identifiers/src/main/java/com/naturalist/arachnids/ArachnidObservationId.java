package com.naturalist.arachnids;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for an arachnid {@code OrganismObservation}. */
public final class ArachnidObservationId extends EntityId {

    private ArachnidObservationId(UUID value) {
        super(value);
    }

    public static ArachnidObservationId of(UUID value) {
        return new ArachnidObservationId(value);
    }

    public static ArachnidObservationId create() {
        return new ArachnidObservationId(EntityId.newUUID());
    }
}
