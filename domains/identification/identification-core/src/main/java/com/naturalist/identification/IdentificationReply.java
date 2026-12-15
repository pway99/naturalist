package com.naturalist.identification;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The vision model's reply to {@link IdentificationPrompt}, parsed: whether it found the target, whether the
 * photo shows an address, and its proposal when it identified one.
 *
 * @param addressSeen what address the model saw; set whenever {@code revealsAddress} is
 * @param answer      the proposal, present only when the outcome is {@link Outcome#IDENTIFIED}
 * @param modelNote   the model's words to the naturalist when it did not identify the target, if any
 */
record IdentificationReply(
        Outcome outcome,
        Boolean revealsAddress,
        @Nullable String addressSeen,
        @Nullable ProposedAnswer answer,
        @Nullable String modelNote
) implements ValueObject {

    /** What the model made of the target words. */
    enum Outcome {
        /** It found the target and identified it. */
        IDENTIFIED,
        /** The target is not in the photo. */
        NOT_FOUND,
        /** No single organism in the photo matches the target. */
        TOO_MANY
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(outcome, "outcome")
                .isTrue((outcome == Outcome.IDENTIFIED) == (answer != null), "answerOnlyWhenIdentified")
                .valueObjectOrNull(answer, "answer")
                .notNull(revealsAddress, "revealsAddress")
                .when(Boolean.TRUE.equals(revealsAddress), c -> c.notBlank(addressSeen, "addressSeen"))
                .maxLength(modelNote, IdentificationOutcome.NotKept.MAX_MODEL_NOTE_LENGTH, "modelNote");
    }
}
