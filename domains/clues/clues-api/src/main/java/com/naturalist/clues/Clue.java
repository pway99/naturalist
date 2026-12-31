package com.naturalist.clues;

import com.naturalist.ddd.ReadModel;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * A question about an organism that a record answers.
 *
 * @param prompt the question; it never holds the answer's name
 */
public record Clue(ClueKind kind, Description prompt, ClueAnswer answer) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(kind, "kind")
                .valueObject(prompt, "prompt")
                .readModel(answer, "answer");
    }
}
