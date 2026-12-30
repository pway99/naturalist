package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * What a {@link Pattern} is about: one participant, or one interaction between two of them.
 */
public sealed interface PatternSubject extends ValueObject permits PatternSubject.Of, PatternSubject.Between {

    /**
     * Every entry the participant is in: the sightings it took part in, the stakeouts of it, and the stakeouts that
     * found it, a zone's included.
     */
    record Of(EntityRef participant) implements PatternSubject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.valueObject(participant, "participant");
        }
    }

    /**
     * Every entry with the interaction {@code (subject, kind, object)}: the sightings that have it and the stakeouts
     * of {@code object} that found {@code subject} in that way. A zone's stakeout records no interaction, so it is
     * never one of them.
     */
    record Between(EntityRef subject, InteractionKind kind, EntityRef object) implements PatternSubject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObject(subject, "subject")
                    .notNull(kind, "kind")
                    .valueObject(object, "object");
        }
    }
}
