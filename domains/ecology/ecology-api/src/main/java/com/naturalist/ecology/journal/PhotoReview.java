package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ReadModel;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observation.Identification;
import com.naturalist.photos.PhotoId;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * One journal photo waiting for review, as the reviewer sees it: the photo, the organism it is submitted for, when, by
 * whom, and the model's identification when its sighting carries one. It carries nothing else of the sighting: never
 * its zone, sub-zone, area or notes, which stay private to the naturalist.
 */
public record PhotoReview(
        SightingPhotoId id,
        PhotoId photo,
        EntityRef subject,
        Instant submittedOn,
        NaturalistName naturalist,
        @Nullable Identification identification
) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .entityId(photo, "photo")
                .valueObject(subject, "subject")
                .notNull(submittedOn, "submittedOn")
                .identifier(naturalist, "naturalist")
                .valueObjectOrNull(identification, "identification");
    }
}
