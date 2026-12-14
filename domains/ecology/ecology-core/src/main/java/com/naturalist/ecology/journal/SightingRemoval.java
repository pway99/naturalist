package com.naturalist.ecology.journal;

import com.naturalist.ddd.Aggregate;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.function.Consumer;

/**
 * Write-side consistency boundary for deleting a sighting: the sighting and every photo row that belongs to
 * it, which must go before it does.
 */
record SightingRemoval(Sighting sighting, List<SightingPhoto> photos) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntity(sighting, "sighting")
                .noNullElements(photos, "photos")
                .isTrue(photosBelongToSighting(), "photosBelongToSighting");
    }

    private boolean photosBelongToSighting() {
        if (sighting == null || photos == null) {
            return true;
        }
        return photos.stream().allMatch(photo -> photo != null && sighting.id().equals(photo.sightingId()));
    }
}
