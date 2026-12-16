package com.naturalist.ecology.journal;

import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reads the review queue: the journal photos submitted for sharing, across naturalists. A page is one read of the
 * submitted photos and one batched read of their sightings; each {@link PhotoReview} takes from the sighting only its
 * naturalist and its identification, never its place or notes.
 */
@DomainService
class EcologyPhotoReviewQueryImpl implements PhotoReviewQuery {

    private static final Observer observer = Observer.forClass(EcologyPhotoReviewQueryImpl.class);
    private final JournalRepository.SightingRepository sightings;
    private final JournalRepository.SightingPhotoRepository photos;

    EcologyPhotoReviewQueryImpl(JournalRepository.SightingRepository sightings,
                                JournalRepository.SightingPhotoRepository photos) {
        this.sightings = Objects.requireNonNull(sightings, "sightings");
        this.photos = Objects.requireNonNull(photos, "photos");
    }

    @Override
    public Page<PhotoReview> pending(PageRequest request) {
        MethodObserver methodObserver = observer.forMethod("pending");
        methodObserver.arguments(i -> i
                .valueObject(request, "request"))
                .throwWhenInvalid();
        Page<SightingPhoto> submitted = photos.getByShareStatus(ShareStatus.SUBMITTED, request);
        // a stored row that fails its rules is counted and left out of the queue
        List<SightingPhoto> readable = submitted.content().stream()
                .filter(methodObserver.validState(Level.WARN, (s, photo) -> s.namedEntity(photo, "photo")))
                // the read asked for SUBMITTED shares: a row that answers otherwise is counted and left out
                .filter(methodObserver.validState(Level.WARN, (s, photo) -> s
                        .isTrue(photo.share() != null && photo.share().status() == ShareStatus.SUBMITTED,
                                "submitted")))
                .toList();
        Set<SightingId> sightingIds = readable.stream().map(SightingPhoto::sightingId).collect(Collectors.toSet());
        Map<SightingId, Sighting> owning = sightings.getByEntityNameSet(sightingIds).stream()
                .collect(Collectors.toMap(Sighting::id, Function.identity()));
        List<PhotoReview> reviews = readable.stream()
                .map(photo -> review(methodObserver, photo, owning.get(photo.sightingId())))
                .flatMap(Optional::stream)
                .toList();
        return new Page<>(reviews, submitted.pageNumber(), submitted.pageSize(), submitted.pagesAheadKnown(),
                submitted.moreBeyondLookahead());
    }

    @Override
    public Optional<PhotoReview> pending(SightingPhotoId id) {
        MethodObserver methodObserver = observer.forMethod("pending");
        methodObserver.arguments(i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        Optional<SightingPhoto> waiting = photos.getByName(id)
                .filter(methodObserver.validState(Level.WARN, (s, photo) -> s.namedEntity(photo, "photo")))
                .filter(photo -> photo.share() != null && photo.share().status() == ShareStatus.SUBMITTED);
        if (waiting.isEmpty()) {
            return Optional.empty();
        }
        return review(methodObserver, waiting.get(), sightings.getByName(waiting.get().sightingId()).orElse(null));
    }

    /**
     * The review of a submitted photo, from its sighting's naturalist and identification; empty, counted at WARN, when
     * the sighting is missing or the review is not well formed (no naturalist, a broken identification).
     */
    private static Optional<PhotoReview> review(MethodObserver methodObserver, SightingPhoto photo,
                                                @Nullable Sighting sighting) {
        if (methodObserver.state(s -> s.notNull(sighting, "sighting")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        PhotoReview review = new PhotoReview(photo.id(), photo.photo(), photo.share().subject(),
                photo.share().submittedOn(), sighting.observedBy(), sighting.identification());
        if (methodObserver.state(s -> s.readModel(review, "review")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of(review);
    }
}
