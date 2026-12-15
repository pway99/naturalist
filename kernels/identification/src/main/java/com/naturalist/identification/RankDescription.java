package com.naturalist.identification;

import com.naturalist.ddd.ValueObject;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * A rank's four Durrell descriptions and diagnostic features, as {@link RankDescriptionWriter} wrote
 * them. {@code extrasJson} is the receiving domain's extra fields as one JSON object, or null when none
 * were asked for or none came back. {@code fallback} is true when generation failed and the description
 * is the placeholder text.
 */
public record RankDescription(
        Description description,
        List<String> features,
        @Nullable String extrasJson,
        Boolean fallback
) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(description, "description")
                .notNull(features, "features")
                .whenNotNull(features, c -> c.noNullElements(features, "features"))
                .whenNotNull(extrasJson, c -> c.notBlank(extrasJson, "extrasJson"))
                .notNull(fallback, "fallback");
    }
}
