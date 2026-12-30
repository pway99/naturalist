package com.naturalist.vertebrates;

import com.naturalist.ddd.Entity;
import com.naturalist.ddd.EntityId;

/**
 * One recorded fact about a rank of vertebrates: what it eats, how it nests, whether it is venomous. A rank holds at
 * most one fact of each kind, and a rank with none takes the one recorded nearest above it, so {@code subject} says
 * which rank a shown fact was recorded for.
 */
public interface VertebrateFact<ID extends EntityId> extends Entity<ID> {

    /** The rank this fact was recorded for. */
    VertebrateRankName subject();

    /**
     * Whether this fact also holds for the ranks below {@link #subject} that have none of their own. It does, unless a
     * kind of fact says otherwise.
     */
    default boolean holdsBelow() {
        return true;
    }
}
