package com.naturalist.ecology.journal;

import com.naturalist.ddd.Aggregate;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * Write-side consistency boundary for deleting a stakeout. Every find row that belongs to it goes before it does, by the
 * stakeout's id. It holds only what a delete needs, so a stored stakeout that breaks a rule of the whole
 * {@link Stakeout} (two finds of one subject and kind, say) can still be deleted.
 */
record StakeoutRemoval(StakeoutInfo info) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntity(info, "info");
    }
}
