package com.naturalist.vision;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/** A photo for the model to read, and where it was taken when that is known. */
public record Image(
        byte[] bytes,
        String mediaType,
        @Nullable String location
) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(bytes, "bytes")
                .notBlank(mediaType, "mediaType");
    }
}
