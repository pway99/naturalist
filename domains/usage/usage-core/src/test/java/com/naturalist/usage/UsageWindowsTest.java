package com.naturalist.usage;

import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UsageWindowsTest {

    @Test
    void calendarDayWindowStartsAndResetsAtUtcMidnight() {
        UsageCounter rule = new UsageCounter(UsageCounterId.create(), UsageCounterName.of("identification"),
                UsageScope.GLOBAL, WindowKind.CALENDAR_DAY, null, 50, true);
        Instant now = Instant.parse("2026-08-25T14:30:00Z");
        assertThat(UsageWindows.windowStart(rule, now)).isEqualTo(Instant.parse("2026-08-25T00:00:00Z"));
        assertThat(UsageWindows.resetAt(rule, now)).isEqualTo(Instant.parse("2026-08-26T00:00:00Z"));
        assertThat(UsageWindows.alertPeriod(rule, now)).isEqualTo("daily-2026-08-25");
    }

    @Test
    void sinceWindowStartsAtConfiguredInstant() {
        Instant since = Instant.parse("2026-08-01T00:00:00Z");
        UsageCounter rule = new UsageCounter(UsageCounterId.create(), UsageCounterName.of("identification"),
                UsageScope.GLOBAL, WindowKind.SINCE, since, 650, true);
        Instant now = Instant.parse("2026-08-25T14:30:00Z");
        assertThat(UsageWindows.windowStart(rule, now)).isEqualTo(since);
        assertThat(UsageWindows.alertPeriod(rule, now)).isEqualTo("monthly-2026-08");
    }

    @Test
    void aRuleBrokenOutsideItsWindow_stillHasAWindow() {
        UsageCounter rule = new UsageCounter(UsageCounterId.create(), UsageCounterName.of("identification"),
                UsageScope.GLOBAL, WindowKind.CALENDAR_DAY, null, -1, true);
        Instant now = Instant.parse("2026-08-25T14:30:00Z");
        assertThat(UsageWindows.windowStart(rule, now)).isEqualTo(Instant.parse("2026-08-25T00:00:00Z"));
        assertThat(UsageWindows.resetAt(rule, now)).isEqualTo(Instant.parse("2026-08-26T00:00:00Z"));
        assertThat(UsageWindows.alertPeriod(rule, now)).isEqualTo("daily-2026-08-25");
    }

    @Test
    void aSinceRuleWithNoStart_isRefused() {
        UsageCounter rule = new UsageCounter(UsageCounterId.create(), UsageCounterName.of("identification"),
                UsageScope.GLOBAL, WindowKind.SINCE, null, 650, true);
        assertThatThrownBy(() -> UsageWindows.windowStart(rule, Instant.parse("2026-08-25T14:30:00Z")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("windowStart.rule.sinceWindowHasStart");
    }
}
