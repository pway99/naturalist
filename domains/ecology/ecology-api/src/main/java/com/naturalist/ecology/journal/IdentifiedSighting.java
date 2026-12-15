package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.ecology.SightingId;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * What became of a sighting recorded with one participant identified from a photo: it was recorded with the
 * identified participant, or the identification was not kept and nothing was written.
 */
public sealed interface IdentifiedSighting extends ValueObject {

    /**
     * Recorded: the sighting holds the identified participant, its photo shows it, and the sighting carries the
     * model's identification.
     *
     * @param id          the sighting
     * @param identified  the catalogue entry the photo was identified as
     * @param routingNote the model's note when the identification was routed somewhere unexpected, if any
     */
    record Recorded(SightingId id, EntityRef identified, @Nullable String routingNote) implements IdentifiedSighting {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .entityId(id, "id")
                    .valueObject(identified, "identified");
        }
    }

    /**
     * Not kept: nothing was written, and the form shows the model's answer for the row.
     *
     * @param reason         why the identification was not kept, by the identification pipeline's own name
     *                       ({@code NOT_FOUND}, {@code TOO_MANY}, {@code NO_RECEIVER}, {@code REVEALS_ADDRESS})
     * @param scientificName the deepest name the model proposed, if it proposed one
     * @param commonName     the model's common name, if it gave one
     * @param modelNote      the model's own words when it did not identify the target, if any
     * @param addressSeen    the address the model saw, when that is why
     */
    record NotKept(String reason, @Nullable String scientificName, @Nullable String commonName,
                   @Nullable String modelNote, @Nullable String addressSeen) implements IdentifiedSighting {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(reason, "reason");
        }
    }
}
