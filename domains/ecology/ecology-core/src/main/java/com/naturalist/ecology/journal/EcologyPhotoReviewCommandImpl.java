package com.naturalist.ecology.journal;

import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoCommand;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * The reviewer's decisions on a submitted journal photo. Approval hands the photo to the organism domain of its
 * subject through that domain's {@link SharedPhotoReceiver}, publishes the same stored photo and marks the share
 * shared, in that order; a return marks it returned with the reviewer's note. Only a submitted photo is decided, so one
 * photo is never handed to its domain twice by two approvals.
 */
@DomainService
class EcologyPhotoReviewCommandImpl implements PhotoReviewCommand {

    private static final Observer observer = Observer.forClass(EcologyPhotoReviewCommandImpl.class);
    private final JournalRepository.SightingRepository sightings;
    private final JournalRepository.SightingPhotoRepository photos;
    private final PhotoCommand photoStore;
    private final EcologySharedPhotoReceivers receivers;

    EcologyPhotoReviewCommandImpl(JournalRepository.SightingRepository sightings,
                                  JournalRepository.SightingPhotoRepository photos, PhotoCommand photoStore,
                                  EcologySharedPhotoReceivers receivers) {
        this.sightings = Objects.requireNonNull(sightings, "sightings");
        this.photos = Objects.requireNonNull(photos, "photos");
        this.photoStore = Objects.requireNonNull(photoStore, "photoStore");
        this.receivers = Objects.requireNonNull(receivers, "receivers");
    }

    @Override
    public PhotoReview approve(SightingPhotoId photoId) {
        MethodObserver methodObserver = observer.forMethod("approve");
        methodObserver.arguments(i -> i
                .entityId(photoId, "photoId"))
                .throwWhenInvalid();
        SightingPhoto photo = submitted(methodObserver, photoId);
        PhotoShare share = photo.share();
        Optional<Sighting> found = sightings.getByName(photo.sightingId());
        methodObserver.state(s -> s.isPresent(found, "entryFound"))
                .throwWhenInvalid(EntryNotFoundException::new);
        Sighting sighting = found.get();
        SharedPhotoReceiver receiver = receivers.forDomain(share.subject().domain());
        SightingPhoto shared = photo.withShare(
                new PhotoShare(share.subject(), ShareStatus.SHARED, share.submittedOn(), Instant.now(), null));
        PhotoReview review = review(photo, sighting);
        // what the organism domain is handed: who saw it and when, never where or the notes
        methodObserver
                .state(s -> s
                        .notNull(receiver, "receiverForSubject")
                        .notNull(sighting.observedOn(), "observedOn")
                        .namedEntity(shared, "shared")
                        .readModel(review, "review"))
                .throwWhenInvalid();
        receiver.share(share.subject(), photo.photo(), sighting.observedBy(), sighting.observedOn());
        // the organism domain now holds the photo: a failure from here on leaves the share submitted, and approving
        // again repairs it, since the organism domain's share is idempotent on the photo
        try {
            photoStore.publish(photo.photo());
        } catch (RuntimeException e) {
            methodObserver.noticeError("photoPublish", e, Handling.RETHROWN);
            throw e;
        }
        try {
            photos.update(shared);
        } catch (RuntimeException e) {
            methodObserver.noticeError("photoUpdate", e, Handling.RETHROWN);
            throw e;
        }
        return review;
    }

    @Override
    public PhotoReview returnWithNote(SightingPhotoId photoId, String note) {
        MethodObserver methodObserver = observer.forMethod("returnWithNote");
        methodObserver.arguments(i -> i
                .entityId(photoId, "photoId")
                .notBlank(note, "note")
                .maxLength(note, PhotoShare.MAX_NOTE_LENGTH, "note"))
                .throwWhenInvalid();
        SightingPhoto photo = submitted(methodObserver, photoId);
        PhotoShare share = photo.share();
        SightingPhoto returned = photo.withShare(
                new PhotoShare(share.subject(), ShareStatus.RETURNED, share.submittedOn(), Instant.now(), note.strip()));
        Optional<Sighting> found = sightings.getByName(photo.sightingId());
        methodObserver.state(s -> s.isPresent(found, "entryFound"))
                .throwWhenInvalid(EntryNotFoundException::new);
        Sighting sighting = found.get();
        PhotoReview review = review(photo, sighting);
        methodObserver
                .state(s -> s
                        .namedEntity(returned, "returned")
                        .readModel(review, "review"))
                .throwWhenInvalid();
        photos.update(returned);
        return review;
    }

    /** The submitted photo's review: its share, and who saw it; nothing else of the sighting. */
    private static PhotoReview review(SightingPhoto photo, Sighting sighting) {
        return new PhotoReview(photo.id(), photo.photo(), photo.share().subject(), photo.share().submittedOn(),
                sighting.observedBy(), sighting.identification());
    }

    /** The photo, once it is known to exist, to be well formed and to be waiting for review ({@code submitted}). */
    private SightingPhoto submitted(MethodObserver methodObserver, SightingPhotoId id) {
        Optional<SightingPhoto> foundPhoto = photos.getByName(id);
        methodObserver.state(s -> s.isPresent(foundPhoto, "entryFound"))
                .throwWhenInvalid(EntryNotFoundException::new);
        SightingPhoto photo = foundPhoto.get();
        methodObserver
                .state(s -> s
                        .namedEntity(photo, "photo")
                        .isTrue(photo.share() != null && photo.share().status() == ShareStatus.SUBMITTED, "submitted"))
                .throwWhenInvalid();
        return photo;
    }
}
