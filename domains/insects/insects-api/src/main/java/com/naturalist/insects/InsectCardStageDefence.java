package com.naturalist.insects;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * A life stage's part in the species' chemical defence.
 *
 * @param role      the part in words: "Acquisition", "Retention", "Expression", "Maternal transfer"
 * @param note      what the stage does, in the catalogue's words
 * @param compounds the compounds it carries, each a link into the relationship graph
 */
public record InsectCardStageDefence(String role, @Nullable String note, List<InsectCardLink> compounds)
        implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(role, "role")
                .valueObjectCollection(compounds, "compounds");
    }
}
