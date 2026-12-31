package com.naturalist.catalog;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * The catalogue links touching a set of entries, without what the entries at either end are ({@link Surroundings} has
 * both).
 *
 * @param complete false when a domain could not be asked, so a link it holds may be missing
 */
public record EntityLinks(RelationCollection relations, Boolean complete) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .behavioralCollection(relations, "relations")
                .notNull(complete, "complete");
    }
}
