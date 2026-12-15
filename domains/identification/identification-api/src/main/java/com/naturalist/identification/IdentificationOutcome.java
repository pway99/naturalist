package com.naturalist.identification;

import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observation.Identification;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * What became of an identification: a receiver kept it, or it was not kept and the reply says why.
 */
public sealed interface IdentificationOutcome extends ValueObject {

    /** Why a reply was not kept. */
    enum Reason {
        /** The model did not see the target in the photo. */
        NOT_FOUND,
        /** Too much in the photo to pick one subject. */
        TOO_MANY,
        /** EOL placed it under no receiver's anchor: no domain can keep it yet. */
        NO_RECEIVER,
        /** The photo shows an address; it is never handed to a receiver. */
        REVEALS_ADDRESS
    }

    /**
     * A receiver kept it.
     *
     * @param landing           the identified rank, for the landing page
     * @param routingNote       the model's note when EOL routed it somewhere unexpected, if any
     * @param checkedAgainstEol false when it was routed by the model's own names
     * @param identification    the model's own confidence, evidence and runner-up candidates, whichever way the
     *                          photo was kept
     */
    record Received(EntityRef landing, @Nullable String routingNote, Boolean checkedAgainstEol,
                    Identification identification)
            implements IdentificationOutcome {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObject(landing, "landing")
                    .notNull(checkedAgainstEol, "checkedAgainstEol")
                    .valueObject(identification, "identification");
        }
    }

    /**
     * Not kept: the photo was deleted and the reply is shown. {@code addressSeen} says what address the
     * model saw, and is required when that is the reason. {@code answer} is required when no receiver keeps
     * it, so the page can name what it was. {@code modelNote} is the model's own words to the naturalist when it
     * did not identify the target (what it does see), at most {@link #MAX_MODEL_NOTE_LENGTH} characters.
     */
    record NotKept(Reason reason, @Nullable ProposedAnswer answer, @Nullable EolPlacement placement,
                   @Nullable String addressSeen, @Nullable String modelNote) implements IdentificationOutcome {

        /** The longest model note a reply that was not kept carries. */
        public static final int MAX_MODEL_NOTE_LENGTH = 1000;

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notNull(reason, "reason")
                    .valueObjectOrNull(answer, "answer")
                    .readModelOrNull(placement, "placement")
                    .when(reason == Reason.REVEALS_ADDRESS, c -> c.notBlank(addressSeen, "addressSeen"))
                    .when(reason == Reason.NO_RECEIVER, c -> c.notNull(answer, "answer"))
                    .maxLength(modelNote, MAX_MODEL_NOTE_LENGTH, "modelNote");
        }
    }
}
