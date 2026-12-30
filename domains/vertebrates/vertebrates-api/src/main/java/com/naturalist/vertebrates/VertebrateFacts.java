package com.naturalist.vertebrates;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;
import com.naturalist.vertebrates.bird.BirdNesting;
import com.naturalist.vertebrates.reptile.ReptileBirth;
import com.naturalist.vertebrates.reptile.ReptileVenom;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Everything the catalogue can say of one rank beyond its name and description: its {@code group}, taken from its order,
 * and one fact of each kind where one is known. A fact's {@code subject} is {@code rank} itself or the rank above it was
 * recorded for ({@link #inherited}).
 * <p>
 * A null fact is one nobody has recorded, and a page says so where it matters: a reptile with no {@code venom} is shown
 * as not known, with a warning not to touch, never as harmless.
 */
public record VertebrateFacts(
        VertebrateRankName rank,
        VertebrateGroup group,
        @Nullable VertebrateDiet diet,
        @Nullable VertebrateActivity activity,
        @Nullable BirdNesting nesting,
        @Nullable ReptileVenom venom,
        @Nullable ReptileBirth birth
) implements ReadModel {

    private static final Observer observer = Observer.forClass(VertebrateFacts.class);

    /** Whether {@code fact} was recorded for a rank above this one. */
    public boolean inherited(VertebrateFact<?> fact) {
        observer.arguments("inherited", i -> i
                .namedEntity(fact, "fact"))
                .throwWhenInvalid();
        return !rank.equals(fact.subject());
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .identifier(rank, "rank")
                .notNull(group, "group")
                .namedEntityOrNull(diet, "diet")
                .namedEntityOrNull(activity, "activity")
                .namedEntityOrNull(nesting, "nesting")
                .namedEntityOrNull(venom, "venom")
                .namedEntityOrNull(birth, "birth");
    }
}
