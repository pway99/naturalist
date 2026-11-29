package com.naturalist.usage;

import com.naturalist.ddd.Entity;
import com.naturalist.observability.Constraints;

import java.time.Instant;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * A raised threshold event for one {@link UsageCounter} over one period slug —
 * a warning or hard-stop crossing that a naturalist (or operator) may need to
 * see. Deduplicated per {@code (counter, scope, kind, period)}; {@code emailed}
 * and {@code acknowledged} track delivery and operator response.
 *
 * <p>The period names a window of the alert's scope: a {@link AlertScope#DAILY} alert's period is
 * {@code daily-<yyyy-MM-dd>}, a {@link AlertScope#MONTHLY} one's is {@code monthly-<yyyy-MM>} (the UTC date or month
 * the alert was raised in), as {@code UsageWindows.alertPeriod} writes them.
 */
public record UsageAlert(
        UsageAlertId id,
        UsageCounterName counter,
        AlertScope scope,
        AlertKind kind,
        String period,
        String message,
        Instant at,
        Boolean emailed,
        Boolean acknowledged
) implements Entity<UsageAlertId> {

    /** The longest period slug the store holds (the {@code usage_alert.period} column). */
    public static final Integer MAX_PERIOD_LENGTH = 64;

    private static final Pattern DAILY_PERIOD = Pattern.compile("daily-\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern MONTHLY_PERIOD = Pattern.compile("monthly-\\d{4}-\\d{2}");

    public UsageAlert withEmailed(Boolean newEmailed) {
        return new UsageAlert(id, counter, scope, kind, period, message, at, newEmailed, acknowledged);
    }

    public UsageAlert withAcknowledged(Boolean newAcknowledged) {
        return new UsageAlert(id, counter, scope, kind, period, message, at, emailed, newAcknowledged);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .identifier(counter, "counter")
                .notNull(scope, "scope")
                .notNull(kind, "kind")
                .notBlank(period, "period")
                .maxLength(period, MAX_PERIOD_LENGTH, "period")
                .isTrue(periodMatchesScope(), "periodMatchesScope")
                .notBlank(message, "message")
                .notNull(at, "at")
                .notNull(emailed, "emailed")
                .notNull(acknowledged, "acknowledged");
    }

    /** The period names a window of the scope. True when either is missing: their own checks report that. */
    private boolean periodMatchesScope() {
        if (scope == null || period == null) {
            return true;
        }
        Pattern format = scope == AlertScope.DAILY ? DAILY_PERIOD : MONTHLY_PERIOD;
        return format.matcher(period).matches();
    }
}
