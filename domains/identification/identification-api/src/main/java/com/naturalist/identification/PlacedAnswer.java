package com.naturalist.identification;

import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.data.FileName;
import com.naturalist.ddd.ValueObject;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.OrganismObservation;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * A proposal after EOL placed it, with everything a receiver needs to keep it: who asked, what they asked
 * to identify, their notes and area, and the photo already moved into the receiver's space.
 * {@code storedFile} is null when only the name is kept ({@link IdentificationCommand.Keep#NAME_ONLY}): no photo
 * was moved, and the receiver writes no observation image.
 *
 * <p>{@code placement} is null when the answer was not checked against EOL (no current release, or the
 * placement failed) and was routed by the model's own names.
 */
public record PlacedAnswer(
        ProposedAnswer proposed,
        @Nullable EolPlacement placement,
        NaturalistName naturalist,
        String target,
        @Nullable String notes,
        @Nullable String location,
        @Nullable GridCell area,
        Instant observedOn,
        @Nullable FileName storedFile
) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(proposed, "proposed")
                .readModelOrNull(placement, "placement")
                .entityName(naturalist, "naturalist")
                .notBlank(target, "target")
                .whenNotNull(target, c -> c.maxLength(target.strip(), IdentificationCommand.MAX_TARGET_LENGTH, "target"))
                .whenNotNull(notes, c -> c.maxLength(notes, OrganismObservation.MAX_NOTES_LENGTH, "notes"))
                .valueObjectOrNull(area, "area")
                .notNull(observedOn, "observedOn")
                .namedValueOrNull(storedFile, "storedFile");
    }
}
