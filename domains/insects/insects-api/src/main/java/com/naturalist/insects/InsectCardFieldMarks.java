package com.naturalist.insects;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.function.Consumer;

/**
 * The field marks one rank of the lineage contributes, from most conspicuous to most diagnostic.
 *
 * @param rank  the rank in words ("Order")
 * @param label the rank's scientific name ("Lepidoptera")
 * @param marks the marks, in the catalogue's order
 */
public record InsectCardFieldMarks(String rank, String label, List<String> marks) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(rank, "rank")
                .notBlank(label, "label")
                .noNullElements(marks, "marks");
    }
}
