package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.Aggregate;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Write-side consistency boundary for correcting a sighting: the corrected sighting and the photos whose tags
 * the correction prunes, because they showed a participant it no longer has.
 */
record SightingCorrection(Sighting sighting, List<SightingPhoto> retagged) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntity(sighting, "sighting")
                .observableCollection(retagged, "retagged")
                .isTrue(photosBelongToSighting(), "photosBelongToSighting")
                .isTrue(tagsAreParticipants(), "tagsAreParticipants");
    }

    private boolean photosBelongToSighting() {
        if (sighting == null || retagged == null) {
            return true;
        }
        return retagged.stream().allMatch(photo -> photo != null && Objects.equals(sighting.id(), photo.sightingId()));
    }

    private boolean tagsAreParticipants() {
        if (sighting == null || sighting.participants() == null || retagged == null) {
            return true;
        }
        Set<EntityRef> subjects = sighting.participants().stream()
                .filter(Objects::nonNull)
                .map(Participant::subject)
                .collect(Collectors.toSet());
        return retagged.stream().allMatch(photo -> photo != null && photo.shows() != null
                && subjects.containsAll(photo.shows()));
    }
}
