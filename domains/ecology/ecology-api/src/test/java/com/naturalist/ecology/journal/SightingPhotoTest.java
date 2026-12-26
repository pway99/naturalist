package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoId;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static com.naturalist.ecology.journal.JournalFixtures.BEE;
import static com.naturalist.ecology.journal.JournalFixtures.CLOVER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SightingPhotoTest {

    private static final Observer observer = Observer.forClass(SightingPhotoTest.class);

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static SightingPhoto photo(List<EntityRef> shows) {
        return new SightingPhoto(SightingPhotoId.create(), SightingId.create(),
                Instant.parse("2026-07-01T12:00:00Z"), PhotoId.create(), shows, null);
    }

    @Test
    void photo_withTags_hasNoViolations() {
        assertThat(JournalFixtures.violations(observer, "photo_withTags_hasNoViolations",
                photo(List.of(BEE, CLOVER)))).isEmpty();
    }

    @Test
    void photo_withNullShows_isInvalid() {
        assertThat(JournalFixtures.violations(observer, "photo_withNullShows_isInvalid", photo(null))).isNotEmpty();
    }

    @Test
    void photo_withANullTag_isInvalid() {
        assertThat(JournalFixtures.violations(observer, "photo_withANullTag_isInvalid",
                photo(Arrays.asList(BEE, null)))).isNotEmpty();
    }

    @Test
    void photo_withTheSameSubjectTwice_isInvalid() {
        assertThat(JournalFixtures.violations(observer, "photo_withTheSameSubjectTwice_isInvalid",
                photo(List.of(BEE, BEE)))).contains(".subject.showsDistinct");
    }

    @Test
    void withShows_returnsACopyWithTheNewTags() {
        SightingPhoto bare = photo(List.of());
        assertThat(bare.withShows(List.of(BEE)).shows()).containsExactly(BEE);
        assertThat(bare.shows()).isEmpty();
    }

    @Test
    void withShows_keepsTheShare() {
        PhotoShare share = PhotoShare.submitted(BEE, Instant.parse("2026-07-02T12:00:00Z"));
        SightingPhoto shared = photo(List.of(BEE)).withShare(share);

        assertThat(shared.withShows(List.of(BEE, CLOVER)).share()).isEqualTo(share);
    }

    @Test
    void withShare_returnsACopyCarryingTheShare() {
        SightingPhoto bare = photo(List.of(BEE));
        PhotoShare share = PhotoShare.submitted(BEE, Instant.parse("2026-07-02T12:00:00Z"));

        assertThat(bare.withShare(share).share()).isEqualTo(share);
        assertThat(bare.share()).isNull();
    }

    @Test
    void photo_withAnInvalidShare_isInvalid() {
        SightingPhoto photo = photo(List.of(BEE)).withShare(new PhotoShare(BEE, ShareStatus.RETURNED,
                Instant.parse("2026-07-02T12:00:00Z"), Instant.parse("2026-07-03T12:00:00Z"), null));

        assertThat(JournalFixtures.violations(observer, "photo_withAnInvalidShare_isInvalid", photo))
                .anyMatch(v -> v.endsWith("noteWhenReturned"));
    }

    @Test
    void photo_withAShareMissingItsSubject_isInvalidWithoutThrowing() {
        SightingPhoto photo = photo(List.of()).withShare(new PhotoShare(null, ShareStatus.SUBMITTED,
                Instant.parse("2026-07-02T12:00:00Z"), null, null));

        assertThat(JournalFixtures.violations(observer, "photo_withAShareMissingItsSubject_isInvalidWithoutThrowing",
                photo)).anyMatch(v -> v.endsWith("subject")).noneMatch(v -> v.endsWith("shareSubjectShown"));
        assertThat(photo.keepsShareSubject(List.of())).isTrue();
        assertThat(photo.retag(List.of()).share()).isEqualTo(photo.share());
    }

    @Test
    void photo_sharedForASubjectItDoesNotShow_isInvalid() {
        SightingPhoto photo = photo(List.of(CLOVER))
                .withShare(PhotoShare.submitted(BEE, Instant.parse("2026-07-02T12:00:00Z")));

        assertThat(JournalFixtures.violations(observer, "photo_sharedForASubjectItDoesNotShow_isInvalid", photo))
                .anyMatch(v -> v.endsWith("shareSubjectShown"));
    }

    @Test
    void retag_keepingTheSharedSubject_keepsTheShare() {
        PhotoShare share = PhotoShare.submitted(BEE, Instant.parse("2026-07-02T12:00:00Z"));
        SightingPhoto shared = photo(List.of(BEE, CLOVER)).withShare(share);

        assertThat(shared.retag(List.of(BEE)).share()).isEqualTo(share);
    }

    @Test
    void retag_droppingTheSubjectOfAReturnedShare_clearsIt() {
        SightingPhoto returned = photo(List.of(BEE, CLOVER)).withShare(new PhotoShare(BEE, ShareStatus.RETURNED,
                Instant.parse("2026-07-02T12:00:00Z"), Instant.parse("2026-07-03T12:00:00Z"), "Out of focus."));

        SightingPhoto retagged = returned.retag(List.of(CLOVER));

        assertThat(retagged.shows()).containsExactly(CLOVER);
        assertThat(retagged.share()).isNull();
    }

    @Test
    void keepsShareSubject_isFalseOnlyForASubmittedOrSharedSubjectDropped() {
        Instant submitted = Instant.parse("2026-07-02T12:00:00Z");
        Instant reviewed = Instant.parse("2026-07-03T12:00:00Z");
        SightingPhoto bare = photo(List.of(BEE, CLOVER));

        assertThat(bare.keepsShareSubject(List.of())).isTrue();
        assertThat(bare.withShare(PhotoShare.submitted(BEE, submitted)).keepsShareSubject(List.of(CLOVER))).isFalse();
        assertThat(bare.withShare(PhotoShare.submitted(BEE, submitted)).keepsShareSubject(List.of(BEE))).isTrue();
        assertThat(bare.withShare(new PhotoShare(BEE, ShareStatus.SHARED, submitted, reviewed, null))
                .keepsShareSubject(List.of(CLOVER))).isFalse();
        assertThat(bare.withShare(new PhotoShare(BEE, ShareStatus.RETURNED, submitted, reviewed, "Blurred."))
                .keepsShareSubject(List.of(CLOVER))).isTrue();
    }

    @Test
    void retag_nullShows_isRefusedAndCounted() {
        SightingPhoto shared = photo(List.of(BEE)).withShare(PhotoShare.submitted(BEE, Instant.parse("2026-07-02T12:00:00Z")));

        assertThatThrownBy(() -> shared.retag(null)).isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("SightingPhoto.retag.shows")).hasSize(1);
    }

    @Test
    void keepsShareSubject_nullShows_isRefusedAndCounted() {
        SightingPhoto shared = photo(List.of(BEE)).withShare(PhotoShare.submitted(BEE, Instant.parse("2026-07-02T12:00:00Z")));

        assertThatThrownBy(() -> shared.keepsShareSubject(null)).isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("SightingPhoto.keepsShareSubject.shows")).hasSize(1);
    }

    @Test
    void retagAndKeepsShareSubject_aBadOrganism_areRefused() {
        SightingPhoto shared = photo(List.of(BEE)).withShare(PhotoShare.submitted(BEE, Instant.parse("2026-07-02T12:00:00Z")));
        List<EntityRef> shows = List.of(BEE, new EntityRef(BEE.domain(), null));

        assertThatThrownBy(() -> shared.retag(shows)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> shared.keepsShareSubject(shows)).isInstanceOf(InvariantViolationException.class);
    }
}
