package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/** A different EOL Dynamic Hierarchy release is now the one served: whatever was built from the old one is stale. */
public record EolHierarchyChanged() implements ValueObject {

    public static EolHierarchyChanged of() {
        return new EolHierarchyChanged();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> {
        };
    }
}
