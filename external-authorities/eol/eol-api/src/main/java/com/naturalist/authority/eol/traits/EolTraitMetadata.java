package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * An extra fact about trait records, shared across them: a reference above all, or a measurement date, locality,
 * contributor, body part or life stage. Its value is never another page.
 */
public record EolTraitMetadata(
        EolMetadataName name,
        EolTermUri predicate,
        EolTraitValue value
) implements NamedEntity<EolMetadataName> {

    /** True unless the value is another EOL page, which metadata never states. */
    boolean notPageValue() {
        return !(value instanceof EolTraitValue.PageValue);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValue(predicate, "predicate")
                .valueObject(value, "value")
                .isTrue(notPageValue(), "notPageValue");
    }
}
