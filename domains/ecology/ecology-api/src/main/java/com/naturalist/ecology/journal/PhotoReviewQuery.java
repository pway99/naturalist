package com.naturalist.ecology.journal;

import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingPhotoId;

import java.util.Optional;

/**
 * The review queue's reads: the journal photos submitted for sharing, across every naturalist. Only the reviewer (the
 * admin) reads it; each answer is a {@link PhotoReview}, which carries none of the sighting's place or notes.
 */
public interface PhotoReviewQuery {

    /**
     * One page of the photos waiting for review, across naturalists, oldest submitted first, then by id: one read of
     * the page's photos and one batched read of their sightings. A photo whose row or sighting cannot be read whole is
     * left out, counted at WARN.
     */
    Page<PhotoReview> pending(PageRequest request);

    /** The photo with the id while it waits for review, else empty: one that is missing, private or decided. */
    Optional<PhotoReview> pending(SightingPhotoId id);
}
