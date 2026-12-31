package com.naturalist.clues;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * A candidate that became one of the clues, with the name its answer is told by.
 *
 * @param label          the common name, or the scientific name when it has none or is not catalogued
 * @param scientificName the catalogue's name, or EOL's for an organism not catalogued
 */
record ChosenClue(ClueCandidate candidate, String label, String scientificName) implements ValueObject {

    ClueKind kind() {
        return candidate.kind();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(candidate, "candidate")
                .notBlank(label, "label")
                .notBlank(scientificName, "scientificName");
    }
}
