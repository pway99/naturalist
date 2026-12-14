package com.naturalist.ecology.log;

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

class WatchTest {

    private static final Observer observer = Observer.forClass(WatchTest.class);

    private static Watch watch(Duration duration, List<Watch.Found> found) {
        return new Watch(WatchId.create(), NaturalistName.of("pat"), new Participant(CLOVER, null, null),
                Instant.parse("2026-07-01T12:00:00Z"), duration, found, null, null, null, null);
    }

    @Test
    void valid_hasNoViolations() {
        Watch watch = watch(Duration.ofMinutes(10), List.of(new Watch.Found(BEE, InteractionKind.NECTAR_FROM, 3)));
        assertThat(LogFixtures.violations(observer, "valid_hasNoViolations", watch)).isEmpty();
    }

    @Test
    void aWatchThatSawNothing_isValid() {
        assertThat(LogFixtures.violations(observer, "aWatchThatSawNothing_isValid",
                watch(Duration.ofMinutes(10), List.of()))).isEmpty();
    }

    @Test
    void thirtySeconds_isRefused() {
        assertThat(LogFixtures.violations(observer, "thirtySeconds_isRefused",
                watch(Duration.ofSeconds(30), List.of()))).containsExactly(".subject.durationInRange");
    }

    @Test
    void fourHoursAndAMinute_isRefused() {
        assertThat(LogFixtures.violations(observer, "fourHoursAndAMinute_isRefused",
                watch(Duration.ofHours(4).plusMinutes(1), List.of()))).containsExactly(".subject.durationInRange");
    }

    @Test
    void theBounds_areAccepted() {
        assertThat(LogFixtures.violations(observer, "oneMinute", watch(Duration.ofMinutes(1), List.of()))).isEmpty();
        assertThat(LogFixtures.violations(observer, "fourHours", watch(Duration.ofHours(4), List.of()))).isEmpty();
    }

    @Test
    void theTargetAmongTheFound_isRefused() {
        Watch watch = watch(Duration.ofMinutes(10), List.of(new Watch.Found(CLOVER, InteractionKind.VISITS, 1)));
        assertThat(LogFixtures.violations(observer, "theTargetAmongTheFound_isRefused", watch))
                .containsExactly(".subject.targetNotFound");
    }

    @Test
    void foundCountZero_isRefused() {
        Watch watch = watch(Duration.ofMinutes(10), List.of(new Watch.Found(BEE, InteractionKind.VISITS, 0)));
        assertThat(LogFixtures.violations(observer, "foundCountZero_isRefused", watch))
                .containsExactly(".subject.found.[0].countPositive");
    }
}
