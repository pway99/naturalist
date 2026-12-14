package com.naturalist.ecology.log;

import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.WatchId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static com.naturalist.ecology.log.LogFixtures.BEE;
import static com.naturalist.ecology.log.LogFixtures.CLOVER;
import static org.assertj.core.api.Assertions.assertThat;

class PatternTest {

    private static final Observer observer = Observer.forClass(PatternTest.class);
    private static final Instant AT = Instant.parse("2026-07-01T12:00:00Z");

    private static Sighting sighting() {
        return new Sighting(SightingId.create(), NaturalistName.of("pat"), List.of(new Participant(BEE, null, null)),
                List.of(), AT, null, null, null, null, null);
    }

    private static Watch watch() {
        return new Watch(WatchId.create(), NaturalistName.of("pat"), new Participant(CLOVER, null, null), AT,
                Duration.ofMinutes(10), List.of(), null, null, null, null);
    }

    private static Pattern pattern(List<SightingId> sightings, List<WatchId> watches, List<LogEntry> entries) {
        return new Pattern(new PatternSubject.Of(BEE), null, null, List.of(), List.of(), List.of(), sightings,
                watches, entries);
    }

    @Test
    void entriesThatAreTheCounts_areValid() {
        Sighting sighting = sighting();
        Watch watch = watch();
        assertThat(LogFixtures.violations(observer, "entriesThatAreTheCounts_areValid",
                pattern(List.of(sighting.id()), List.of(watch.id()),
                        List.of(new LogEntry.OfSighting(sighting), new LogEntry.OfWatch(watch))))).isEmpty();
    }

    @Test
    void aSightingEntryNotInTheCounts_isRefused() {
        assertThat(LogFixtures.violations(observer, "aSightingEntryNotInTheCounts_isRefused",
                pattern(List.of(), List.of(), List.of(new LogEntry.OfSighting(sighting())))))
                .containsExactly(".subject.entriesMatchCounts");
    }

    @Test
    void aCountedWatchWithoutAnEntry_isRefused() {
        assertThat(LogFixtures.violations(observer, "aCountedWatchWithoutAnEntry_isRefused",
                pattern(List.of(), List.of(WatchId.create()), List.of())))
                .containsExactly(".subject.entriesMatchCounts");
    }

    @Test
    void aStoryEntry_isRefused() {
        Story story = new Story(StoryId.create(), NaturalistName.of("pat"), "title", "body", List.of(), List.of(),
                AT);
        assertThat(LogFixtures.violations(observer, "aStoryEntry_isRefused",
                pattern(List.of(), List.of(), List.of(new LogEntry.OfStory(story)))))
                .containsExactly(".subject.entriesMatchCounts");
    }
}
