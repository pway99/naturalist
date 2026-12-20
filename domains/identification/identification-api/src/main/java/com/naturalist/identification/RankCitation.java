package com.naturalist.identification;

import com.naturalist.authority.OnlineSource;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * A source to cite for one catalogue rank, for the identification pipeline to write to the library.
 *
 * @param rank   the rank the source supports
 * @param source the source cited
 * @param note   why it is cited
 */
public record RankCitation(EntityRef rank, OnlineSource source, String note) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(rank, "rank")
                .namedEntity(source, "source")
                .notBlank(note, "note");
    }
}
