package com.naturalist.vertebrates;

import com.naturalist.ddd.EntityId;

import java.util.UUID;

/** Surrogate UUIDv7 identity for a vertebrate {@code OrganismObservation}. */
public final class VertebrateObservationId extends EntityId {

    private VertebrateObservationId(UUID value) {
        super(value);
    }

    public static VertebrateObservationId of(UUID value) {
        return new VertebrateObservationId(value);
    }

    public static VertebrateObservationId create() {
        return new VertebrateObservationId(EntityId.newUUID());
    }
}
