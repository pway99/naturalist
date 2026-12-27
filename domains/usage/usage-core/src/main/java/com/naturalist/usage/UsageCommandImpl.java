package com.naturalist.usage;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Write-side adapter for {@link UsageCommand} — the mutation half of what was a
 * single combined {@code UsageBudgetService}, now over an append-only event log
 * rather than upserted tally rows. {@link #reserve(NaturalistName)} consults
 * {@link UsageQuery#reserveState} (the ONE gated, batched read — see
 * {@link UsageQueryImpl}) for every active rule on the {@code identification}
 * counter, applies the same all-or-nothing check against each rule's count,
 * then — if every rule passes — inserts one {@link UsageEvent}. There is no
 * upsert: the event just inserted is exactly what the next read counts.
 *
 * <p>An {@link EntitlementLookup#isEntitled entitled} naturalist bypasses the
 * public-bucket rules entirely (today: nobody, via {@link EntitlementLookup#none()}
 * — the seam exists for a future credit-balance check).
 *
 * <p><b>Every method here is {@code synchronized} on this instance.</b> The reserve
 * algorithm is check-then-insert across several repository round trips
 * (including the {@code query.reserveState} call), so the synchronization
 * boundary — not the in-memory mock or a future RDBMS adapter — is what prevents
 * two concurrent callers from both observing {@code used == limit - 1} and both
 * inserting past the limit. {@code release} shares the event log it removes from. {@code acknowledge}, {@code claimUnsentAlerts} and
 * {@code releaseClaim} are synchronized alongside it for the same reason the original combined service
 * synchronized every method: they share the same alert-repository state
 * {@code reserve}'s warning/hard-stop dedup writes to.
 *
 * <p><b>The injected {@link Clock} is expected to be UTC-zoned</b> — see
 * {@link UsageWindows} for why.
 */
@DomainService
class UsageCommandImpl implements UsageCommand {

    private static final UsageCounterName COUNTER = UsageCounterName.of("identification");
    private static final UsageCounterName REFUSED = UsageCounterName.of("identification-refused");
    private static final Observer observer = Observer.forClass(UsageCommandImpl.class);

    private final UsageQuery query;
    private final EntitlementLookup entitlements;
    private final int warningPercent;
    private final Clock clock;
    private final UsageRepository.EventRepository events;
    private final UsageRepository.AlertRepository alerts;

    UsageCommandImpl(UsageQuery query,
                     EntitlementLookup entitlements,
                     WarningPercent warningPercent,
                     Clock clock,
                     UsageRepository.EventRepository events,
                     UsageRepository.AlertRepository alerts) {
        this.query = query;
        this.entitlements = entitlements;
        this.warningPercent = warningPercent.value();
        this.clock = clock;
        this.events = events;
        this.alerts = alerts;
    }

    @Override
    public synchronized void reserve(NaturalistName naturalist) {
        MethodObserver methodObserver = observer.forMethod("reserve");
        methodObserver.arguments(i -> i.identifier(naturalist, "naturalist")).throwWhenInvalid();
        Instant now = clock.instant();

        if (!entitlements.isEntitled(naturalist)) {                 // PUBLIC bucket
            UsageQuery.ReserveState state = query.reserveState(COUNTER, naturalist, now);
            methodObserver.state(s -> s.readModel(state, "state")).throwWhenInvalid();
            for (UsageQuery.CounterUsage cu : state.counters()) {
                UsageCounter rule = cu.rule();
                if (cu.used() > rule.limit() - 1 && rule.scope() == UsageScope.GLOBAL) {
                    recordAlert(AlertKind.HARD_STOP, rule, cu.used(), now);
                }
                methodObserver.state(s -> s
                        .atMost(cu.used(), rule.limit() - 1, "withinBudget"))
                        .throwWhenInvalid(() -> new BudgetExceededException(limitKindOf(rule), UsageWindows.resetAt(rule, now)));
                if (rule.scope() == UsageScope.GLOBAL
                        && cu.used() + 1 == UsagePolicy.warningThreshold(rule.limit(), warningPercent)) {
                    recordAlert(AlertKind.WARNING, rule, cu.used() + 1, now);
                }
            }
        }
        // ENTITLED bucket falls straight through (future: credit-balance check).
        UsageEvent event = new UsageEvent(UsageEventId.create(), COUNTER, naturalist, now);
        methodObserver.state(s -> s.observable(event, "event")).throwWhenInvalid();
        events.insert(event);
    }

    @Override
    public synchronized void release(NaturalistName naturalist) {
        MethodObserver methodObserver = observer.forMethod("release");
        methodObserver.arguments(i -> i.identifier(naturalist, "naturalist")).throwWhenInvalid();
        Optional<UsageEvent> removed = events.deleteLatest(COUNTER, naturalist);
        methodObserver.state(s -> s.isPresent(removed, "reservationFound")).observe(Level.INFO);
    }

    private static LimitKind limitKindOf(UsageCounter rule) {
        if (rule.scope() == UsageScope.PER_USER) {
            return LimitKind.PER_USER;
        }
        return rule.windowKind() == WindowKind.CALENDAR_DAY ? LimitKind.DAILY : LimitKind.MONTHLY;
    }

    /**
     * Records the alert once per period. An alert that does not build valid is counted and not stored: the alert is a
     * side effect of the reservation, so it never replaces the budget refusal or blocks a permitted reservation.
     */
    private void recordAlert(AlertKind kind, UsageCounter rule, Integer used, Instant now) {
        AlertScope scope = UsageWindows.alertScope(rule);
        String period = UsageWindows.alertPeriod(rule, now);
        if (alerts.findDedupKey(COUNTER, scope, kind, period).isEmpty()) {
            UsageAlert alert = new UsageAlert(
                    UsageAlertId.create(), COUNTER, scope, kind, period,
                    UsagePolicy.alertMessage(scope, kind, used, rule.limit()),
                    now, false, false);
            if (observer.state("recordAlert", s -> s.observable(alert, "alert"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return;
            }
            alerts.insert(alert);
        }
    }

    @Override
    public synchronized void acknowledge(UsageAlertId id) {
        MethodObserver methodObserver = observer.forMethod("acknowledge");
        methodObserver.arguments(i -> i.entityId(id, "id")).throwWhenInvalid();
        Optional<UsageAlert> found = alerts.getByName(id);
        methodObserver.state(s -> s.isPresent(found, "alertFound")).throwWhenInvalid();
        UsageAlert alert = found.get();
        methodObserver.state(s -> s.observable(alert, "alert")).throwWhenInvalid();
        UsageAlert acknowledged = alert.withAcknowledged(true);
        methodObserver.state(s -> s
                .namedEntity(acknowledged, "acknowledged"))
                .throwWhenInvalid();
        alerts.save(acknowledged);
    }

    /** Claims every valid unsent alert. An invalid stored alert is counted and left unclaimed; the rest carry on. */
    @Override
    public synchronized List<UsageAlert> claimUnsentAlerts() {
        List<UsageAlert> unsent = alerts.getUnsent();
        List<UsageAlert> claimed = new ArrayList<>();
        for (UsageAlert alert : unsent) {
            if (observer.state("claimUnsentAlerts", s -> s.observable(alert, "alert"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            UsageAlert emailed = alert.withEmailed(true);
            if (observer.state("claimUnsentAlerts", s -> s
                    .namedEntity(emailed, "emailed"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            alerts.save(emailed);
            claimed.add(alert);
        }
        return claimed;
    }

    @Override
    public synchronized void releaseClaim(UsageAlertId id) {
        MethodObserver methodObserver = observer.forMethod("releaseClaim");
        methodObserver.arguments(i -> i.entityId(id, "id")).throwWhenInvalid();
        Optional<UsageAlert> found = alerts.getByName(id);
        methodObserver.state(s -> s.isPresent(found, "alertFound")).throwWhenInvalid();
        UsageAlert alert = found.get();
        methodObserver.state(s -> s.observable(alert, "alert")).throwWhenInvalid();
        UsageAlert unclaimed = alert.withEmailed(false);
        methodObserver.state(s -> s
                .namedEntity(unclaimed, "unclaimed"))
                .throwWhenInvalid();
        alerts.save(unclaimed);
    }

    public void refused(NaturalistName naturalist) {
        MethodObserver methodObserver = observer.forMethod("refused");
        methodObserver.arguments(i -> i.identifier(naturalist, "naturalist")).throwWhenInvalid();
        UsageEvent event = new UsageEvent(UsageEventId.create(), REFUSED, naturalist, clock.instant());
        methodObserver.state(s -> s.observable(event, "event")).throwWhenInvalid();
        events.insert(event);
    }
}
