package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.Entity;
import com.naturalist.ecology.StakeoutFindId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * One thing a stakeout found: a visitor to the watched organism, or something spotted in the watched zone
 * ({@link Found}). A child entity of the {@link Stakeout} it belongs to ({@code stakeoutId}); it has an id of its own
 * so that something, such as a photo, can point at it.
 */
public record StakeoutFind(
        StakeoutFindId id,
        StakeoutId stakeoutId,
        Found found
) implements Entity<StakeoutFindId> {

    /** A new visitor found by an organism's stakeout, with a new id. */
    public static StakeoutFind of(StakeoutId stakeoutId, EntityRef subject, InteractionKind kind, Integer count) {
        return new StakeoutFind(StakeoutFindId.create(), stakeoutId, new Found.Visitor(subject, kind, count));
    }

    /** A new thing spotted by a zone's stakeout, with a new id. */
    public static StakeoutFind spotted(StakeoutId stakeoutId, @Nullable EntityRef subject, @Nullable String words,
                                       @Nullable LookedWhere where, @Nullable Integer count) {
        return new StakeoutFind(StakeoutFindId.create(), stakeoutId, new Found.Spotted(subject, words, where, count));
    }

    /** The organism found, null when it is described in words only. */
    public @Nullable EntityRef subject() {
        return found == null ? null : found.subject();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .entityId(stakeoutId, "stakeoutId")
                .valueObject(found, "found");
    }
}
