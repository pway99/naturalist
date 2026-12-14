package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.observability.Observer;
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
                Instant.parse("2026-07-01T12:00:00Z"), FileName.of("bee.jpg"), shows);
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
}
