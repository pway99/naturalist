package com.naturalist.usage;

import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class UsageAlertTest {

    private static final Observer observer = Observer.forClass(UsageAlertTest.class);

    @Test
    void fullyPopulatedAlertIsValid() {
        MethodObserver methodObserver = observer.forMethod("fullyPopulatedAlertIsValid");
        UsageAlert alert = new UsageAlert(
                UsageAlertId.create(),
                UsageCounterName.of("identification"),
                AlertScope.DAILY,
                AlertKind.WARNING,
                "daily-2026-08-25",
                "daily identification budget warning: 40/50 used",
                Instant.parse("2026-08-25T15:00:00Z"),
                false,
                false);

        InvariantObservation result = methodObserver.namedEntity(alert, "alert");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void allNullComponentsReportEveryViolation() {
        MethodObserver methodObserver = observer.forMethod("allNullComponentsReportEveryViolation");
        UsageAlert alert = new UsageAlert(null, null, null, null, null, null, null, false, false);

        InvariantObservation result = methodObserver.namedEntity(alert, "alert");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".alert.id",
                        ".alert.counter",
                        ".alert.scope",
                        ".alert.kind",
                        ".alert.period",
                        ".alert.message",
                        ".alert.at");
    }

    /** A period names a window of the alert's scope: a daily alert's period is a UTC date, a monthly one's a month. */
    @Test
    void periodThatDoesNotMatchTheScopeIsInvalid() {
        MethodObserver methodObserver = observer.forMethod("periodThatDoesNotMatchTheScopeIsInvalid");

        assertThat(methodObserver.namedEntity(alert(AlertScope.DAILY, "monthly-2026-08"), "alert")
                .violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".alert.periodMatchesScope");
        assertThat(methodObserver.namedEntity(alert(AlertScope.MONTHLY, "daily-2026-08-25"), "alert")
                .violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".alert.periodMatchesScope");
        assertThat(methodObserver.namedEntity(alert(AlertScope.DAILY, "daily-2026-08"), "alert")
                .violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .as("a daily period names a whole date")
                .containsExactly(".alert.periodMatchesScope");
        assertThat(methodObserver.namedEntity(alert(AlertScope.MONTHLY, "monthly-2026-08"), "alert").violations()).isEmpty();
    }

    private static UsageAlert alert(AlertScope scope, String period) {
        return new UsageAlert(
                UsageAlertId.create(),
                UsageCounterName.of("identification"),
                scope,
                AlertKind.WARNING,
                period,
                "identification budget warning: 40/50 used",
                Instant.parse("2026-08-25T15:00:00Z"),
                false,
                false);
    }

    @Test
    void withEmailedReturnsNewInstanceLeavingOriginalUnchanged() {
        UsageAlert alert = new UsageAlert(
                UsageAlertId.create(),
                UsageCounterName.of("identification"),
                AlertScope.MONTHLY,
                AlertKind.HARD_STOP,
                "monthly-2026-08",
                "monthly identification budget hard_stop: 650/650 used",
                Instant.parse("2026-08-25T15:00:00Z"),
                false,
                false);

        UsageAlert updated = alert.withEmailed(true);

        assertThat(updated.emailed()).isTrue();
        assertThat(alert.emailed()).isFalse();
    }

    @Test
    void withAcknowledgedReturnsNewInstanceLeavingOriginalUnchanged() {
        UsageAlert alert = new UsageAlert(
                UsageAlertId.create(),
                UsageCounterName.of("identification"),
                AlertScope.MONTHLY,
                AlertKind.HARD_STOP,
                "monthly-2026-08",
                "monthly identification budget hard_stop: 650/650 used",
                Instant.parse("2026-08-25T15:00:00Z"),
                false,
                false);

        UsageAlert updated = alert.withAcknowledged(true);

        assertThat(updated.acknowledged()).isTrue();
        assertThat(alert.acknowledged()).isFalse();
    }
}
