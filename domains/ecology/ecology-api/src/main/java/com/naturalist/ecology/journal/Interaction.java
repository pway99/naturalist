package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/** One participant doing something ({@code kind}) to another, both of the same sighting. */
public record Interaction(EntityRef subject, InteractionKind kind, EntityRef object) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(subject, "subject")
                .notNull(kind, "kind")
                .valueObject(object, "object")
                .when(subject != null && object != null, c -> c
                        .isTrue(!subject.equals(object), "interactionEndsDiffer"));
    }
}
