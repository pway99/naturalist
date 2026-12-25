package com.naturalist.ecology.journal;

import com.naturalist.ddd.Aggregate;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * Write-side consistency boundary for deleting a sighting. Every photo row that belongs to it goes before it does, by
 * the sighting's id, so a stored photo that breaks its own rules does not keep the sighting from being deleted.
 */
record SightingRemoval(Sighting sighting) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntity(sighting, "sighting");
    }
}
