package com.naturalist.ecology.journal;

import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static com.naturalist.ecology.journal.JournalFixtures.BEE;
import static com.naturalist.ecology.journal.JournalFixtures.CLOVER;
import static org.assertj.core.api.Assertions.assertThat;

class PatternTest {

    private static final Observer observer = Observer.forClass(PatternTest.class);
    private static final Instant AT = Instant.parse("2026-07-01T12:00:00Z");
    private static final LocalDate DAY = LocalDate.of(2026, 7, 1);

    private static Sighting sighting() {
        return new Sighting(SightingId.create(), NaturalistName.of("pat"), List.of(new Participant(BEE, null, null)),
                List.of(), AT, null, null, null, null, null);
    }

    private static Stakeout stakeout() {
        return Stakeout.of(StakeoutInfo.of(NaturalistName.of("pat"), new Participant(CLOVER, null, null), AT,
                Duration.ofMinutes(10), null, null, null, null), List.of());
    }

    private static Pattern pattern(List<SightingId> sightings, List<StakeoutId> stakeouts, List<JournalEntry> entries) {
        return new Pattern(new PatternSubject.Of(BEE), null, null, List.of(), List.of(), List.of(), sightings,
                stakeouts, entries);
    }

    @Test
    void entriesThatAreTheCounts_areValid() {
        Sighting sighting = sighting();
        Stakeout stakeout = stakeout();
        assertThat(JournalFixtures.violations(observer, "entriesThatAreTheCounts_areValid",
                pattern(List.of(sighting.id()), List.of(stakeout.id()),
                        List.of(new JournalEntry.OfSighting(sighting), new JournalEntry.OfStakeout(stakeout))))).isEmpty();
    }

    @Test
    void aSightingEntryNotInTheCounts_isRefused() {
        assertThat(JournalFixtures.violations(observer, "aSightingEntryNotInTheCounts_isRefused",
                pattern(List.of(), List.of(), List.of(new JournalEntry.OfSighting(sighting())))))
                .containsExactly(".subject.entriesMatchCounts");
    }

    @Test
    void aCountedStakeoutWithoutAnEntry_isRefused() {
        assertThat(JournalFixtures.violations(observer, "aCountedStakeoutWithoutAnEntry_isRefused",
                pattern(List.of(), List.of(StakeoutId.create()), List.of())))
                .containsExactly(".subject.entriesMatchCounts");
    }

    @Test
    void aStoryEntry_isRefused() {
        Story story = new Story(StoryId.create(), NaturalistName.of("pat"), "title", "body", List.of(), List.of(),
                AT);
        assertThat(JournalFixtures.violations(observer, "aStoryEntry_isRefused",
                pattern(List.of(), List.of(), List.of(new JournalEntry.OfStory(story)))))
                .containsExactly(".subject.entriesMatchCounts");
    }

    /** A version 4 UUID, which no id of ours has. */
    private static final UUID NOT_VERSION_7 = UUID.fromString("f47ac10b-58cc-4372-a567-0e02b2c3d479");

    @Test
    void anInvalidCountedId_isAViolation() {
        assertThat(JournalFixtures.violations(observer, "anInvalidCountedId_isAViolation",
                pattern(List.of(SightingId.of(NOT_VERSION_7)), List.of(StakeoutId.of(NOT_VERSION_7)), List.of())))
                .contains(".subject.sightings", ".subject.stakeouts");
    }

    @Test
    void anInvalidIdInAGroup_isAViolation() {
        assertThat(JournalFixtures.violations(observer, "anInvalidIdInAGroup_isAViolation",
                new Pattern.Group("loam", 1, List.of(SightingId.of(NOT_VERSION_7)))))
                .containsExactly(".subject.entries");
        assertThat(JournalFixtures.violations(observer, "anInvalidIdInAGroup_isAViolation",
                new Pattern.RateGroup("loam", BigDecimal.ONE, Duration.ofMinutes(10),
                        List.of(StakeoutId.of(NOT_VERSION_7)))))
                .containsExactly(".subject.entries");
    }

    @Test
    void seenOnceOrOverTime_isValid() {
        assertThat(JournalFixtures.violations(observer, "seenOnceOrOverTime_isValid", seen(DAY, DAY))).isEmpty();
        assertThat(JournalFixtures.violations(observer, "seenOnceOrOverTime_isValid", seen(DAY, DAY.plusDays(1)))).isEmpty();
    }

    @Test
    void lastSeenBeforeFirstSeen_isRefused() {
        assertThat(JournalFixtures.violations(observer, "lastSeenBeforeFirstSeen_isRefused", seen(DAY, DAY.minusDays(1))))
                .containsExactly(".subject.lastSeenNotBeforeFirstSeen");
    }

    @Test
    void oneSeenDateWithoutTheOther_isRefused() {
        assertThat(JournalFixtures.violations(observer, "oneSeenDateWithoutTheOther_isRefused", seen(DAY, null)))
                .containsExactly(".subject.firstAndLastSeenTogether");
        assertThat(JournalFixtures.violations(observer, "oneSeenDateWithoutTheOther_isRefused", seen(null, DAY)))
                .containsExactly(".subject.firstAndLastSeenTogether");
    }

    private static Pattern seen(LocalDate first, LocalDate last) {
        return new Pattern(new PatternSubject.Of(BEE), first, last, List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of());
    }
}
