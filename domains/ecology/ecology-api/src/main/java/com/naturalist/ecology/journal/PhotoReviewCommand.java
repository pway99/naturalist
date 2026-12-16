package com.naturalist.ecology.journal;

import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.exception.InvariantViolationException;

/**
 * The reviewer's decisions on a journal photo submitted for sharing: approve it onto its organism's public page, or
 * return it to the naturalist with a note. Only a photo waiting for review may be decided ({@code submitted}); a
 * decided one is refused, so an approval never shares one photo twice.
 */
public interface PhotoReviewCommand {

    /**
     * Shares the photo on its subject's public page, in this order: the {@link SharedPhotoReceiver} of the subject's
     * domain records an observation by the sighting's naturalist on the sighting's date, with an image referring to the
     * same photo; the photo is made public; the share becomes {@code SHARED}. Nothing is copied, and none of the
     * sighting's place or notes goes with it. A failure after the receiver is counted and rethrown, and the share stays
     * {@code SUBMITTED}, and approving again repairs it: the organism domain's share is idempotent on the photo.
     *
     * @return the photo's review as it stood when it was approved
     *
     * @throws EntryNotFoundException      if no photo has the id
     * @throws InvariantViolationException if the photo is not waiting for review, or no receiver keeps its subject's
     *                                     domain, or the receiver refuses the subject
     */
    PhotoReview approve(SightingPhotoId photo);

    /**
     * Returns the photo to its naturalist with {@code note}, which they see beside it; the photo stays private and may
     * be submitted again.
     *
     * @return the photo's review as it stood when it was returned
     *
     * @throws EntryNotFoundException      if no photo has the id
     * @throws InvariantViolationException if the note is blank or too long, or the photo is not waiting for review
     */
    PhotoReview returnWithNote(SightingPhotoId photo, String note);
}
