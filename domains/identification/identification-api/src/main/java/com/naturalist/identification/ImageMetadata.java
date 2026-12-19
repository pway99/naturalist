package com.naturalist.identification;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.function.Consumer;

/** What a naturalist says about a photo they send to be identified: where and when it was taken, each if known. */
public record ImageMetadata(
        @Nullable String location,
        @Nullable Instant capturedAt
) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> {
        };
    }
}
