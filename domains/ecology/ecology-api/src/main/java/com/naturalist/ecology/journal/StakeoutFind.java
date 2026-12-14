package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.Entity;
import com.naturalist.ecology.StakeoutFindId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * One kind of visitor that came to a stakeout's target, how it met the target, and how many. A child entity of the
 * {@link Stakeout} it belongs to ({@code stakeoutId}); it has an id of its own so that something, such as a photo,
 * can point at it.
 */
public record StakeoutFind(
        StakeoutFindId id,
        StakeoutId stakeoutId,
        EntityRef subject,
        InteractionKind kind,
        Integer count
) implements Entity<StakeoutFindId> {

    /** A new find of the stakeout, with a new id. */
    public static StakeoutFind of(StakeoutId stakeoutId, EntityRef subject, InteractionKind kind, Integer count) {
        return new StakeoutFind(StakeoutFindId.create(), stakeoutId, subject, kind, count);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .entityId(stakeoutId, "stakeoutId")
                .valueObject(subject, "subject")
                .notNull(kind, "kind")
                .atLeast(count, 1, "countPositive");
    }
}
