package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * A catalogue entry a participant can be: an organism at any rank, from a domain the journal can store a participant
 * from.
 *
 * @param ref  the catalogue reference a form posts back
 * @param rank the stored rank discriminator of the reference (for example {@code "SPECIES"}), as
 *             {@link ParticipantRefCodec#rankOf} says it
 */
public record ParticipantCandidate(EntityRef ref, String rank) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(ref, "ref")
                .notBlank(rank, "rank");
    }
}
