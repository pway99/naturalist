package com.naturalist.ecology.journal;

import com.naturalist.ddd.ValueObject;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/** Event: a naturalist submitted an identification request, which a worker may now pick up. */
public record IdentificationSubmitted(PendingIdentificationId id) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i.entityId(id, "id");
    }
}
