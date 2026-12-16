package com.naturalist.ecology.journal;

import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static com.naturalist.ecology.journal.JournalFixtures.BEE;
import static org.assertj.core.api.Assertions.assertThat;

class PhotoShareTest {

    private static final Observer observer = Observer.forClass(PhotoShareTest.class);
    private static final Instant SUBMITTED_ON = Instant.parse("2026-07-01T12:00:00Z");
    private static final Instant REVIEWED_ON = Instant.parse("2026-07-02T09:00:00Z");

    @Test
    void submitted_isSubmittedNotYetReviewed_andValid() {
        PhotoShare share = PhotoShare.submitted(BEE, SUBMITTED_ON);

        assertThat(share).isEqualTo(new PhotoShare(BEE, ShareStatus.SUBMITTED, SUBMITTED_ON, null, null));
        assertThat(JournalFixtures.violations(observer, "submitted_isSubmittedNotYetReviewed_andValid", share))
                .isEmpty();
    }

    @Test
    void returned_withANote_isValid() {
        PhotoShare share = new PhotoShare(BEE, ShareStatus.RETURNED, SUBMITTED_ON, REVIEWED_ON, "Too blurry to tell.");

        assertThat(JournalFixtures.violations(observer, "returned_withANote_isValid", share)).isEmpty();
    }

    @Test
    void returned_withoutANote_isInvalid() {
        PhotoShare share = new PhotoShare(BEE, ShareStatus.RETURNED, SUBMITTED_ON, REVIEWED_ON, null);

        assertThat(JournalFixtures.violations(observer, "returned_withoutANote_isInvalid", share))
                .anyMatch(v -> v.endsWith("noteWhenReturned"));
    }

    @Test
    void returned_withABlankNote_isInvalid() {
        PhotoShare share = new PhotoShare(BEE, ShareStatus.RETURNED, SUBMITTED_ON, REVIEWED_ON, " ");

        assertThat(JournalFixtures.violations(observer, "returned_withABlankNote_isInvalid", share))
                .anyMatch(v -> v.endsWith("noteWhenReturned"));
    }

    @Test
    void shared_withoutANote_isValid() {
        PhotoShare share = new PhotoShare(BEE, ShareStatus.SHARED, SUBMITTED_ON, REVIEWED_ON, null);

        assertThat(JournalFixtures.violations(observer, "shared_withoutANote_isValid", share)).isEmpty();
    }

    @Test
    void share_withoutSubjectStatusOrSubmittedOn_isInvalid() {
        assertThat(JournalFixtures.violations(observer, "share_withoutSubject_isInvalid",
                new PhotoShare(null, ShareStatus.SUBMITTED, SUBMITTED_ON, null, null))).isNotEmpty();
        assertThat(JournalFixtures.violations(observer, "share_withoutStatus_isInvalid",
                new PhotoShare(BEE, null, SUBMITTED_ON, null, null))).isNotEmpty();
        assertThat(JournalFixtures.violations(observer, "share_withoutSubmittedOn_isInvalid",
                new PhotoShare(BEE, ShareStatus.SUBMITTED, null, null, null))).isNotEmpty();
    }

    @Test
    void share_withANoteOverTheLimit_isInvalid() {
        PhotoShare share = new PhotoShare(BEE, ShareStatus.RETURNED, SUBMITTED_ON, REVIEWED_ON,
                "x".repeat(PhotoShare.MAX_NOTE_LENGTH + 1));

        assertThat(JournalFixtures.violations(observer, "share_withANoteOverTheLimit_isInvalid", share)).isNotEmpty();
    }

    @Test
    void submitted_withAReviewedOn_isInvalid() {
        PhotoShare share = new PhotoShare(BEE, ShareStatus.SUBMITTED, SUBMITTED_ON, REVIEWED_ON, null);

        assertThat(JournalFixtures.violations(observer, "submitted_withAReviewedOn_isInvalid", share))
                .anyMatch(v -> v.endsWith("notReviewedWhenSubmitted"));
    }

    @Test
    void shared_withoutAReviewedOn_isInvalid() {
        PhotoShare share = new PhotoShare(BEE, ShareStatus.SHARED, SUBMITTED_ON, null, null);

        assertThat(JournalFixtures.violations(observer, "shared_withoutAReviewedOn_isInvalid", share))
                .anyMatch(v -> v.endsWith("reviewedWhenDecided"));
    }

    @Test
    void returned_withoutAReviewedOn_isInvalid() {
        PhotoShare share = new PhotoShare(BEE, ShareStatus.RETURNED, SUBMITTED_ON, null, "Too blurry to tell.");

        assertThat(JournalFixtures.violations(observer, "returned_withoutAReviewedOn_isInvalid", share))
                .anyMatch(v -> v.endsWith("reviewedWhenDecided"));
    }

    @Test
    void reviewedBeforeSubmitted_isInvalid() {
        PhotoShare share = new PhotoShare(BEE, ShareStatus.SHARED, REVIEWED_ON, SUBMITTED_ON, null);

        assertThat(JournalFixtures.violations(observer, "reviewedBeforeSubmitted_isInvalid", share))
                .anyMatch(v -> v.endsWith("reviewedAfterSubmitted"));
    }

    @Test
    void reviewedTheSameInstantItWasSubmitted_isValid() {
        PhotoShare share = new PhotoShare(BEE, ShareStatus.SHARED, SUBMITTED_ON, SUBMITTED_ON, null);

        assertThat(JournalFixtures.violations(observer, "reviewedTheSameInstantItWasSubmitted_isValid", share))
                .isEmpty();
    }
}
