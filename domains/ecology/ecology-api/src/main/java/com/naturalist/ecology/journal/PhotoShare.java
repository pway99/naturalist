package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * A journal photo's request to appear on the public page of {@code subject}, one of the organisms it shows. The
 * naturalist submits it; a reviewer shares it or returns it with a note, at {@code reviewedOn}: never while it is
 * submitted ({@code notReviewedWhenSubmitted}), always once decided ({@code reviewedWhenDecided}), and never before it
 * was submitted ({@code reviewedAfterSubmitted}). A returned share always carries the reviewer's note
 * ({@code noteWhenReturned}). Sharing copies nothing: an approved share refers to the same stored photo.
 */
public record PhotoShare(
        EntityRef subject,
        ShareStatus status,
        Instant submittedOn,
        @Nullable Instant reviewedOn,
        @Nullable String note
) implements ValueObject {

    /** The longest reviewer's note a share may carry. */
    public static final int MAX_NOTE_LENGTH = 2000;

    /** A share of {@code subject} submitted at {@code submittedOn}, not yet reviewed. */
    public static PhotoShare submitted(EntityRef subject, Instant submittedOn) {
        return new PhotoShare(subject, ShareStatus.SUBMITTED, submittedOn, null, null);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(subject, "subject")
                .notNull(status, "status")
                .notNull(submittedOn, "submittedOn")
                .whenNotNull(note, c -> c
                        .notBlank(note, "note")
                        .maxLength(note, MAX_NOTE_LENGTH, "note"))
                .isTrue(status != ShareStatus.RETURNED || (note != null && !note.isBlank()), "noteWhenReturned")
                .isTrue(status != ShareStatus.SUBMITTED || reviewedOn == null, "notReviewedWhenSubmitted")
                .isTrue(status == null || status == ShareStatus.SUBMITTED || reviewedOn != null, "reviewedWhenDecided")
                .isTrue(reviewedOn == null || submittedOn == null || !reviewedOn.isBefore(submittedOn),
                        "reviewedAfterSubmitted");
    }

    /**
     * Whether this share holds its subject on the photo: one under review or shared does, so the photo must keep
     * showing it; a returned one does not, and goes when its subject is no longer shown.
     */
    public boolean holdsSubject() {
        return status == ShareStatus.SUBMITTED || status == ShareStatus.SHARED;
    }
}
