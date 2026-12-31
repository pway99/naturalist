package com.naturalist.clues;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolTraitName;
import com.naturalist.catalog.CataloguedOrganism;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * An organism recorded with the one on the page, that could answer a clue of {@code kind}.
 *
 * @param partner  the organism's EOL page
 * @param organism the catalogue entry on that page; null when there is none
 * @param records  how many records the clue tells of; for the young kinds, only those of the larval sources
 * @param standing how many records decide its place among the kind's candidates
 * @param credited the record the clue is credited to
 */
record ClueCandidate(ClueKind kind, EolPageId partner, @Nullable CataloguedOrganism organism, Integer records,
                     Integer standing, EolTraitName credited) implements ValueObject {

    boolean catalogued() {
        return organism != null;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(kind, "kind")
                .namedValue(partner, "partner")
                .valueObjectOrNull(organism, "organism")
                .atLeast(records, 1, "records")
                .atLeast(standing, 1, "standing")
                .entityName(credited, "credited");
    }
}
