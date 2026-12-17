package com.naturalist.ecology.journal;

import com.naturalist.data.Transaction;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;

import java.util.Objects;

/**
 * Records a kept identification atomically: the waiting request is deleted, then its sighting inserted, or the stored
 * sighting corrected with the photos whose tags the correction prunes. A request that is no longer waiting (discarded
 * while the model worked) stops it before anything is written, with {@link PendingIdentificationGoneException}, counted
 * at ERROR, as every throw out of a transaction is ({@link Transaction#execute} answers nothing, so "not written"
 * cannot be returned); the worker counts it again at INFO. The photo is added after the commit, by the caller, as the
 * photo store is not part of this transaction.
 */
@DomainService
class EcologyRecordKeptIdentificationTransaction extends Transaction<KeptIdentification> {

    private final JournalRepository.PendingIdentificationRepository requests;
    private final JournalRepository.SightingRepository sightings;
    private final JournalRepository.SightingPhotoRepository photos;

    EcologyRecordKeptIdentificationTransaction(JournalRepository.PendingIdentificationRepository requests,
                                               JournalRepository.SightingRepository sightings,
                                               JournalRepository.SightingPhotoRepository photos) {
        this.requests = Objects.requireNonNull(requests, "requests");
        this.sightings = Objects.requireNonNull(sightings, "sightings");
        this.photos = Objects.requireNonNull(photos, "photos");
    }

    @Override
    protected void doExecute(KeptIdentification kept) {
        boolean deleted = requests.deleteWaiting(kept.request());
        // Transaction.execute answers nothing, so "not written" can only leave by a throw, and a throw out of a
        // transaction is counted at ERROR; the worker counts the same request at INFO as the decision it is
        observer().state("doExecute", s -> s.isTrue(deleted, "requestStillPresent"))
                .throwWhenInvalid(Level.ERROR, PendingIdentificationGoneException::new);
        if (Boolean.TRUE.equals(kept.correcting())) {
            sightings.update(kept.sighting());
            for (SightingPhoto photo : kept.retagged()) {
                photos.update(photo);
            }
        } else {
            sightings.insert(kept.sighting());
        }
    }
}
