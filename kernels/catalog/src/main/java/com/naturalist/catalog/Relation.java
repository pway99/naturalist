package com.naturalist.catalog;

import com.naturalist.ddd.ValueObject;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * A labelled link between two entries, owned by one domain.
 *
 * @param why           why the link holds, when the owning domain says
 * @param inheritedFrom the genus or family that owns the link when it was re-sourced to a species
 */
public record Relation(EntityRef from, String label, EntityRef to,
                       @Nullable Description why, @Nullable EntityRef inheritedFrom) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(from, "from")
                .notBlank(label, "label")
                .valueObject(to, "to")
                .valueObjectOrNull(why, "why")
                .valueObjectOrNull(inheritedFrom, "inheritedFrom");
    }
}
