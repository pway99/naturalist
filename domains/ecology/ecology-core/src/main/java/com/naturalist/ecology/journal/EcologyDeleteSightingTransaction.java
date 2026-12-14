package com.naturalist.ecology.journal;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * Deletes a sighting atomically: its photo rows first (the database refuses to delete a sighting a photo still
 * belongs to), then the sighting. Stories that link the sighting lose the link in the repository (hard
 * reference, ON DELETE CASCADE; the mock rewrites them), so nothing here touches a story. The stored files are
 * the caller's to delete after this commits.
 */
@DomainService
class EcologyDeleteSightingTransaction extends Transaction<SightingRemoval> {

    private final JournalRepository.SightingRepository sightings;
    private final JournalRepository.SightingPhotoRepository photos;

    EcologyDeleteSightingTransaction(JournalRepository.SightingRepository sightings,
                                     JournalRepository.SightingPhotoRepository photos) {
        this.sightings = Objects.requireNonNull(sightings, "sightings");
        this.photos = Objects.requireNonNull(photos, "photos");
    }

    @Override
    protected void doExecute(SightingRemoval removal) {
        photos.deleteBySighting(removal.sighting().id());
        sightings.delete(removal.sighting().id());
    }
}
