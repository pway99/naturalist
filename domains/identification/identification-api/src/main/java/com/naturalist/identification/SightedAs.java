package com.naturalist.identification;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observation.OrganismObservation;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * What the person moving a photo says about the sighting of the organism it really shows; nothing recorded for the
 * wrong organism is carried over unless it is given here. {@link RankPhotoCommand} asks for it with the
 * photo as found. It reads no clock: a day to come is refused by the command.
 *
 * @param observedOn when it was seen
 * @param location   where, at most {@link IdentificationCommand#MAX_LOCATION_LENGTH} characters
 * @param notes      the notes, at most {@link OrganismObservation#MAX_NOTES_LENGTH} characters
 */
public record SightedAs(Instant observedOn, @Nullable String location, @Nullable String notes)
        implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(observedOn, "observedOn")
                .whenNotNull(location, c -> c.maxLength(location, IdentificationCommand.MAX_LOCATION_LENGTH,
                        "location"))
                .whenNotNull(notes, c -> c.maxLength(notes, OrganismObservation.MAX_NOTES_LENGTH, "notes"));
    }
}
