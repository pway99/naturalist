package com.naturalist.insects;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.function.Consumer;

/**
 * How an order grows up, from the metamorphosis the insects domain declares on its clade.
 *
 * @param kind   "complete" (four stages), "gradual" or "none"
 * @param label  the kind in words: "Four stages", "Gradual", "No metamorphosis"
 * @param stages the stages it lives, in order: "egg", "larva", "pupa", "adult"
 */
public record InsectOrderGrowth(String kind, String label, List<String> stages) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(kind, "kind")
                .notBlank(label, "label")
                .noNullElements(stages, "stages");
    }
}
