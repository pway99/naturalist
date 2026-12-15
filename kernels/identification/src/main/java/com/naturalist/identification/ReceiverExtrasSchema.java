package com.naturalist.identification;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * A receiving domain's extra fields for a rank description: the {@code properties} of a JSON-schema
 * object, such as {@code {"huntingStrategy": {"type": "string", "enum": [...]}}}. The kernel's own copy of
 * the receiver's schema, so the kernel stays free of {@code identification-api}.
 */
public record ReceiverExtrasSchema(String schemaJson) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(schemaJson, "schemaJson");
    }
}
