package com.naturalist.ecology.journal;

import com.naturalist.ecology.SightingId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static com.naturalist.ecology.journal.JournalFixtures.BEE;
import static org.assertj.core.api.Assertions.assertThat;

class JournalTimelineTest {

    private static final Observer observer = Observer.forClass(JournalTimelineTest.class);

    private static JournalEntry entry() {
        return new JournalEntry.OfSighting(new Sighting(SightingId.create(), NaturalistName.of("pat"),
                List.of(new Participant(BEE, null, null)), List.of(), Instant.parse("2026-07-01T12:00:00Z"), null,
                null, null, null, null));
    }

    @Test
    void olderAtTheLastEntry_isValid() {
        JournalEntry last = entry();
        assertThat(JournalFixtures.violations(observer, "olderAtTheLastEntry_isValid",
                new JournalTimeline(List.of(entry(), last), last.position()))).isEmpty();
    }

    @Test
    void noOlder_isValid() {
        assertThat(JournalFixtures.violations(observer, "noOlder_isValid", new JournalTimeline(List.of(entry()), null)))
                .isEmpty();
    }

    @Test
    void olderElsewhere_isRefused() {
        assertThat(JournalFixtures.violations(observer, "olderElsewhere_isRefused",
                new JournalTimeline(List.of(entry()), entry().position()))).containsExactly(".subject.olderIsLastPosition");
    }

    @Test
    void olderWithoutEntries_isRefused() {
        assertThat(JournalFixtures.violations(observer, "olderWithoutEntries_isRefused",
                new JournalTimeline(List.of(), entry().position()))).containsExactly(".subject.olderIsLastPosition");
    }
}
