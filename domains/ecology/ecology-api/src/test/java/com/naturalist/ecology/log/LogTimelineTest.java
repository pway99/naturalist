package com.naturalist.ecology.log;

import com.naturalist.ecology.SightingId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static com.naturalist.ecology.log.LogFixtures.BEE;
import static org.assertj.core.api.Assertions.assertThat;

class LogTimelineTest {

    private static final Observer observer = Observer.forClass(LogTimelineTest.class);

    private static LogEntry entry() {
        return new LogEntry.OfSighting(new Sighting(SightingId.create(), NaturalistName.of("pat"),
                List.of(new Participant(BEE, null, null)), List.of(), Instant.parse("2026-07-01T12:00:00Z"), null,
                null, null, null, null));
    }

    @Test
    void olderAtTheLastEntry_isValid() {
        LogEntry last = entry();
        assertThat(LogFixtures.violations(observer, "olderAtTheLastEntry_isValid",
                new LogTimeline(List.of(entry(), last), last.position()))).isEmpty();
    }

    @Test
    void noOlder_isValid() {
        assertThat(LogFixtures.violations(observer, "noOlder_isValid", new LogTimeline(List.of(entry()), null)))
                .isEmpty();
    }

    @Test
    void olderElsewhere_isRefused() {
        assertThat(LogFixtures.violations(observer, "olderElsewhere_isRefused",
                new LogTimeline(List.of(entry()), entry().position()))).containsExactly(".subject.olderIsLastPosition");
    }

    @Test
    void olderWithoutEntries_isRefused() {
        assertThat(LogFixtures.violations(observer, "olderWithoutEntries_isRefused",
                new LogTimeline(List.of(), entry().position()))).containsExactly(".subject.olderIsLastPosition");
    }
}
