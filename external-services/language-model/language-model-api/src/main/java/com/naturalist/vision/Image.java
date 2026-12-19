package com.naturalist.vision;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/** A picture for the model to read: a photo, a report, a label. */
public record Image(
        byte[] bytes,
        String mediaType
) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(bytes, "bytes")
                .notBlank(mediaType, "mediaType");
    }
}
