package com.naturalist.insects;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * An entry of another domain a species card names: a nectar plant, a defence compound.
 *
 * @param id    {@code <domain>/<slug>}, which the relationship graph takes as its focus
 * @param label the entry's name read from its slug; the card does not ask its domain
 */
public record InsectCardLink(String id, String label) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(id, "id")
                .notBlank(label, "label");
    }
}
