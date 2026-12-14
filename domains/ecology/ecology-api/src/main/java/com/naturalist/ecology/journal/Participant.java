package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * One organism (or kind of organism) taking part in a sighting or a stakeout: a catalogue entry at any rank, as
 * the {@link EntityRef} the graph already draws, with an optional count and life stage.
 */
public record Participant(EntityRef subject, @Nullable Integer count, @Nullable String stage) implements ValueObject {

    /** The longest life-stage text a participant may carry. */
    public static final int MAX_STAGE_LENGTH = 40;

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(subject, "subject")
                .atLeastOrNull(count, 1, "countPositive")
                .whenNotNull(stage, c -> c
                        .notBlank(stage, "stage")
                        .maxLength(stage, MAX_STAGE_LENGTH, "stage"));
    }
}
