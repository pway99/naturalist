package com.naturalist.ecology.journal;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * What a {@link Stakeout} watches: one organism, or a zone.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = StakeoutTarget.OfOrganism.class, name = "ORGANISM"),
        @JsonSubTypes.Type(value = StakeoutTarget.OfZone.class, name = "ZONE")
})
public sealed interface StakeoutTarget extends ValueObject {

    /** The organism watched, null for a zone. */
    @JsonIgnore
    @Nullable
    EntityRef organism();

    /** A watch of one organism. */
    record OfOrganism(Participant participant) implements StakeoutTarget {

        @Override
        public @Nullable EntityRef organism() {
            return participant == null ? null : participant.subject();
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObject(participant, "participant");
        }
    }

    /** A watch of a zone. The zone is {@link StakeoutInfo#zone()}, held once. */
    record OfZone() implements StakeoutTarget {

        @Override
        public @Nullable EntityRef organism() {
            return null;
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> {
            };
        }
    }
}
