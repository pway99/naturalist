package com.naturalist.insects;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * One step of a species card's breadcrumb.
 *
 * @param rank  the rank in words: "Order", "Family", "Genus", "Species"
 * @param slug  the rank's catalogue slug
 * @param label its scientific name ("Papilionidae", "Battus philenor")
 */
public record InsectCardRank(String rank, String slug, String label) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(rank, "rank")
                .notBlank(slug, "slug")
                .notBlank(label, "label");
    }
}
