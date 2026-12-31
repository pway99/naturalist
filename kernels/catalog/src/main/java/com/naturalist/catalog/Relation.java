package com.naturalist.catalog;

import com.naturalist.ddd.ValueObject;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * A labelled link between two entries, owned by one domain.
 *
 * @param kind          what the one does to the other, with its label and its questions
 * @param why           why the link holds, when the owning domain says
 * @param inheritedFrom the genus or family that owns the link when it was re-sourced to a species
 */
public record Relation(EntityRef from, LinkKind kind, EntityRef to,
                       @Nullable Description why, @Nullable EntityRef inheritedFrom) implements ValueObject {

    /** The link in words, as the graph draws it ("larva eats"). */
    public String label() {
        return kind.label();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(from, "from")
                .notNull(kind, "kind")
                .valueObject(to, "to")
                .valueObjectOrNull(why, "why")
                .valueObjectOrNull(inheritedFrom, "inheritedFrom");
    }
}
