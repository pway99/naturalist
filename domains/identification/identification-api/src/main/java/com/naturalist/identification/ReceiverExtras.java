package com.naturalist.identification;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * A receiving domain's own fields in the identification tool, filled when the model believes the subject
 * falls in that domain.
 *
 * @param key         the block's name in the tool and in {@link ProposedAnswer#extrasJson()}, e.g. {@code "insect"}
 * @param schemaJson  the {@code properties} of a JSON-schema object
 * @param instruction one prompt line saying when and how to fill the block
 */
public record ReceiverExtras(String key, String schemaJson, String instruction) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(key, "key")
                .notBlank(schemaJson, "schemaJson")
                .notBlank(instruction, "instruction");
    }
}
