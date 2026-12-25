package com.naturalist.ecology.journal;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageUpload;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The one participant row of a sighting form that identifies from a photo instead of searching the catalogue: the
 * photo, what in it to identify ({@code target}, the same text the identify page takes), and the count and life
 * stage the participant gets once it is named. {@code location} (the naturalist's words for where) and {@code area}
 * (a claimed grid cell) are context for the model only: neither is stored through the row. The sighting's own area is
 * a separate argument of {@code recordIdentified}.
 */
public record IdentifyRow(ImageUpload photo, String target, @Nullable Integer count, @Nullable String stage,
                          @Nullable String location, @Nullable GridCell area)
        implements ValueObject {

    /** The longest "what should we identify?" text, after trimming. */
    public static final int MAX_TARGET_LENGTH = 200;

    /** The longest typed location, after trimming. */
    public static final int MAX_LOCATION_LENGTH = 200;

    /** A row the sighting form posts: no location or area beyond the sighting's own. */
    public static IdentifyRow of(ImageUpload photo, String target, @Nullable Integer count, @Nullable String stage) {
        return new IdentifyRow(photo, target, count, stage, null, null);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(photo, "photo")
                .notBlank(target, "target")
                .maxLength(target == null ? null : target.strip(), MAX_TARGET_LENGTH, "target")
                .atLeastOrNull(count, 1, "countPositive")
                .whenNotNull(stage, c -> c
                        .notBlank(stage, "stage")
                        .maxLength(stage, Participant.MAX_STAGE_LENGTH, "stage"))
                .maxLength(location == null ? null : location.strip(), MAX_LOCATION_LENGTH, "location")
                .valueObjectOrNull(area, "area");
    }
}
