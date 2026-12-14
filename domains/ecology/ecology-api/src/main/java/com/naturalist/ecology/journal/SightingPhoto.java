package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.ddd.Entity;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.observability.Constraints;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A photo attached to a sighting; the bytes live in the image store under {@code resourceName}. {@code shows} are
 * the participants of its sighting it shows; that they are participants is the photo command's check.
 */
public record SightingPhoto(
        SightingPhotoId id,
        SightingId sightingId,
        Instant dateAdded,
        FileName resourceName,
        List<EntityRef> shows
) implements Entity<SightingPhotoId> {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .entityId(sightingId, "sightingId")
                .notNull(dateAdded, "dateAdded")
                .namedValue(resourceName, "resourceName")
                .noNullElements(shows, "shows")
                .valueObjectCollection(shows, "shows")
                .isTrue(showsDistinct(), "showsDistinct");
    }

    /** A copy of this photo showing {@code shows}. */
    public SightingPhoto withShows(List<EntityRef> shows) {
        return new SightingPhoto(id, sightingId, dateAdded, resourceName, shows);
    }

    private boolean showsDistinct() {
        if (shows == null) {
            return true;
        }
        Set<EntityRef> seen = new HashSet<>();
        for (EntityRef subject : shows) {
            if (subject != null && !seen.add(subject)) {
                return false;
            }
        }
        return true;
    }
}
