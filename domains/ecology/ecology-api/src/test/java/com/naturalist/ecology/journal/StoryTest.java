package com.naturalist.ecology.journal;

import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class StoryTest {

    private static final Observer observer = Observer.forClass(StoryTest.class);

    private static Story story(String title, String body, List<SightingId> sightings, List<StakeoutId> stakeouts) {
        return new Story(StoryId.create(), NaturalistName.of("pat"), title, body, sightings, stakeouts,
                Instant.parse("2026-07-01T12:00:00Z"));
    }

    @Test
    void valid_hasNoViolations() {
        assertThat(JournalFixtures.violations(observer, "valid_hasNoViolations",
                story("Bees on clover", "They came at noon.", List.of(SightingId.create()), List.of(StakeoutId.create()))))
                .isEmpty();
    }

    @Test
    void emptyLinks_areValid() {
        assertThat(JournalFixtures.violations(observer, "emptyLinks_areValid",
                story("Bees on clover", "They came at noon.", List.of(), List.of()))).isEmpty();
    }

    @Test
    void linkedIdThatIsNotVersionSeven_isRefused() {
        SightingId notSeven = SightingId.of(UUID.fromString("123e4567-e89b-42d3-a456-426614174000"));
        assertThat(JournalFixtures.violations(observer, "linkedIdThatIsNotVersionSeven_isRefused",
                story("title", "body", List.of(notSeven), List.of()))).containsExactly(".subject.sightings");
    }

    @Test
    void missingLinks_areRefused() {
        assertThat(JournalFixtures.violations(observer, "missingLinks_areRefused", story("title", "body", null, null)))
                .containsExactlyInAnyOrder(".subject.sightings", ".subject.stakeouts");
    }

    @Test
    void blankTitle_isRefused() {
        assertThat(JournalFixtures.violations(observer, "blankTitle_isRefused", story("  ", "body", List.of(), List.of())))
                .containsExactly(".subject.title");
    }

    @Test
    void title_isCappedAtOneHundredAndTwentyCharacters() {
        assertThat(JournalFixtures.violations(observer, "title_121",
                story("t".repeat(121), "body", List.of(), List.of()))).containsExactly(".subject.title");
        assertThat(JournalFixtures.violations(observer, "title_120",
                story("t".repeat(120), "body", List.of(), List.of()))).isEmpty();
    }

    @Test
    void body_isCappedAtTenThousandCharacters() {
        assertThat(JournalFixtures.violations(observer, "body_10001",
                story("title", "b".repeat(10001), List.of(), List.of()))).containsExactly(".subject.body");
        assertThat(JournalFixtures.violations(observer, "body_10000",
                story("title", "b".repeat(10000), List.of(), List.of()))).isEmpty();
    }

    @Test
    void withoutSighting_andWithoutStakeout_dropOnlyThatLink() {
        SightingId kept = SightingId.create();
        SightingId dropped = SightingId.create();
        StakeoutId keptStakeout = StakeoutId.create();
        StakeoutId droppedStakeout = StakeoutId.create();
        Story story = story("title", "body", List.of(kept, dropped), List.of(keptStakeout, droppedStakeout));

        Story trimmed = story.withoutSighting(dropped).withoutStakeout(droppedStakeout);

        assertThat(trimmed.sightings()).containsExactly(kept);
        assertThat(trimmed.stakeouts()).containsExactly(keptStakeout);
        assertThat(trimmed.id()).isEqualTo(story.id());
    }
}
