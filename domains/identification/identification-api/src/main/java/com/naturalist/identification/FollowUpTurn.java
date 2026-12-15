package com.naturalist.identification;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * A receiver's second turn on the open vision exchange (insects' feature reuse): the result to hand back
 * for the first tool call, and the tool the model answers next. The pipeline sends it and hands the reply
 * to {@link IdentificationReceiver#prepare}.
 */
public record FollowUpTurn(String toolResultJson, ToolSchemaText nextTool) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(toolResultJson, "toolResultJson")
                .valueObject(nextTool, "nextTool");
    }

    /** A tool's schema as text, so this api does not depend on {@code vision}'s {@code ToolSchema}. */
    public record ToolSchemaText(String name, String description, String parametersJson) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(name, "name")
                    .notBlank(description, "description")
                    .notBlank(parametersJson, "parametersJson");
        }
    }
}
