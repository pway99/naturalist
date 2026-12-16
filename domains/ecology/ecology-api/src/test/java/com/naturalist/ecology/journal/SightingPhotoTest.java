package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static com.naturalist.ecology.journal.JournalFixtures.BEE;
import static com.naturalist.ecology.journal.JournalFixtures.CLOVER;
import static org.assertj.core.api.Assertions.assertThat;

class SightingPhotoTest {

    private static final Observer observer = Observer.forClass(SightingPhotoTest.class);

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
}
