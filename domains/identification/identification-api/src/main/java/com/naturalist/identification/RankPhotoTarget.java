package com.naturalist.identification;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/** What a moved photo really shows: an organism the catalogue holds, or one named by its EOL page. */
public sealed interface RankPhotoTarget extends ValueObject {

    /**
     * A rank already in the catalogue.
     *
     * @param ref the rank
     */
    record Organism(EntityRef ref) implements RankPhotoTarget {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObject(ref, "ref");
        }
    }

    /**
     * An EOL page, with the other links that support it; the page's rank is created when the catalogue lacks it.
     *
     * @param links the page and the links to cite
     */
    record Page(CorrectionLinks links) implements RankPhotoTarget {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObject(links, "links");
        }
    }
}
