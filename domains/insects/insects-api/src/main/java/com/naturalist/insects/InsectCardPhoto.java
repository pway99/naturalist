package com.naturalist.insects;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.photos.PhotoId;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * One photo on a species card, served at {@code /photos/{photo}} and its tile at {@code /photos/{photo}/tile}.
 *
 * @param added      when the photo joined the catalogue
 * @param yours      whether the viewer took it; false for an anonymous viewer
 * @param observedOn when the viewer saw it, for their own photo only
 */
public record InsectCardPhoto(PhotoId photo, Instant added, boolean yours, @Nullable Instant observedOn)
        implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(photo, "photo")
                .notNull(added, "added")
                .isTrue(yours || observedOn == null, "observedOnOnlyForYours");
    }
}
