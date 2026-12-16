package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * One participant of a naturalist's sightings in one zone, and in how many of those sightings it was seen.
 *
 * @param ref       the catalogue entry, at the rank it was recorded
 * @param sightings the naturalist's sightings in the zone it took part in, at least one
 */
public record ParticipantSeen(EntityRef ref, Integer sightings) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(ref, "ref")
                .atLeast(sightings, 1, "sightingsPositive");
    }
}
