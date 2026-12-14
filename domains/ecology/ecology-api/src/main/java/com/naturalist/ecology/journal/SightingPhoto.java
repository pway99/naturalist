package com.naturalist.ecology.journal;

import com.naturalist.data.FileName;
import com.naturalist.ddd.Entity;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.observability.Constraints;

import java.time.Instant;
import java.util.function.Consumer;

/** A photo attached to a sighting; the bytes live in the image store under {@code resourceName}. */
public record SightingPhoto(
        SightingPhotoId id,
        SightingId sightingId,
        Instant dateAdded,
        FileName resourceName
) implements Entity<SightingPhotoId> {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .entityId(sightingId, "sightingId")
                .notNull(dateAdded, "dateAdded")
                .namedValue(resourceName, "resourceName");
    }
}
