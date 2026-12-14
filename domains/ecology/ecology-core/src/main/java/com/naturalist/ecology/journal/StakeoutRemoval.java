package com.naturalist.ecology.journal;

import com.naturalist.ddd.Aggregate;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Write-side consistency boundary for deleting a stakeout: its info and every find row that belongs to it, which must
 * go before it does. It holds only the rules a delete needs, so a stored stakeout that breaks a rule of the whole
 * {@link Stakeout} (two finds of one subject and kind, say) can still be deleted.
 */
record StakeoutRemoval(StakeoutInfo info, List<StakeoutFind> finds) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntity(info, "info")
                .noNullElements(finds, "finds")
                .isTrue(findsBelongToStakeout(), "findsBelongToStakeout");
    }

    private boolean findsBelongToStakeout() {
        if (info == null || finds == null) {
            return true;
        }
        return finds.stream().allMatch(find -> find != null && Objects.equals(info.id(), find.stakeoutId()));
    }
}
