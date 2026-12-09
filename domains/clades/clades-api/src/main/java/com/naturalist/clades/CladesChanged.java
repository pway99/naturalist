package com.naturalist.clades;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/** A clade was saved: the event {@link CladeCommand#save} publishes once the write has committed. */
public record CladesChanged(CladeName clade) implements ValueObject {

    public static CladesChanged of(CladeName clade) {
        return new CladesChanged(clade);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i.entityName(clade, "clade");
    }
}
