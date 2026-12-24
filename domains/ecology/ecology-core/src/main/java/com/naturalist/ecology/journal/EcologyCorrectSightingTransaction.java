package com.naturalist.ecology.journal;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;


/**
 * Corrects a sighting atomically: the sighting, then the photos whose tags the correction prunes, so a photo
 * never shows a participant its sighting no longer has.
 */
@DomainService
class EcologyCorrectSightingTransaction extends Transaction<SightingCorrection> {

    private final JournalRepository.SightingRepository sightings;
    private final JournalRepository.SightingPhotoRepository photos;

    EcologyCorrectSightingTransaction(JournalRepository.SightingRepository sightings,
                                      JournalRepository.SightingPhotoRepository photos) {
        this.sightings = sightings;
        this.photos = photos;
    }

    @Override
    protected void doExecute(SightingCorrection correction) {
        sightings.update(correction.sighting());
        for (SightingPhoto photo : correction.retagged()) {
            photos.update(photo);
        }
    }
}
