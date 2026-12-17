package com.naturalist.ecology.journal;

import com.naturalist.ddd.Aggregate;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Write-side consistency boundary for a kept identification: the request it settles goes, and the sighting it describes
 * is written in its place, together. {@code correcting} says whether the sighting is a stored one being corrected (with
 * the photos whose tags the correction prunes) or a new one; a new one retags nothing.
 */
record KeptIdentification(PendingIdentificationId request, Sighting sighting, Boolean correcting,
                          List<SightingPhoto> retagged) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(request, "request")
                .namedEntity(sighting, "sighting")
                .notNull(correcting, "correcting")
                .observableCollection(retagged, "retagged")
                .isTrue(!Boolean.FALSE.equals(correcting) || retagged == null || retagged.isEmpty(),
                        "newSightingRetagsNothing")
                .isTrue(photosBelongToSighting(), "photosBelongToSighting");
    }

    private boolean photosBelongToSighting() {
        if (sighting == null || retagged == null) {
            return true;
        }
        return retagged.stream().allMatch(photo -> photo != null && Objects.equals(sighting.id(), photo.sightingId()));
    }
}
