package com.naturalist.usage;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * Flat persistence view of {@link UsageAlert} — a raised-threshold event, a surrogate-UUID {@code Entity}
 * with no foreign keys. {@code counter} is a soft activity slug. The dedup key
 * {@code (counter, scope, kind, period)} is a DDL-only composite UNIQUE.
 */
@DboSchema(table = "usage_alert", primaryKey = "id", entity = UsageAlert.class)
final class UsageAlertDbo implements Dbo {
    String id;
    String counter;
    String scope;
    String kind;
    String period;
    String message;
    Instant at;
    Boolean emailed;
    Boolean acknowledged;

    private static final Observer observer = Observer.forClass(UsageAlertDbo.class);

    static UsageAlertDbo from(UsageAlert alert) {
        observer.arguments("from", i -> i.namedEntity(alert, "alert")).throwWhenInvalid();
        UsageAlertDbo d = new UsageAlertDbo();
        d.id = NamedValues.value(alert.id()).toString();
        d.counter = NamedValues.value(alert.counter());
        d.scope = alert.scope().name();
        d.kind = alert.kind().name();
        d.period = alert.period();
        d.message = alert.message();
        d.at = alert.at();
        d.emailed = alert.emailed();
        d.acknowledged = alert.acknowledged();
        return d;
    }

    UsageAlert toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new UsageAlert(
                NamedValues.read(UsageAlertId.class, id),
                UsageCounterName.of(counter),
                Enums.named(AlertScope.class, scope),
                Enums.named(AlertKind.class, kind),
                period,
                message,
                at,
                emailed,
                acknowledged);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .isTrue(NamedValues.read(UsageAlertId.class, id) != null, "idIsUuid")
                .kebabFormat(counter, "counter")
                .maxLength(counter, 64, "counter")
                .notBlank(scope, "scope")
                .maxLength(scope, 24, "scope")
                .enumValue(scope, AlertScope.class, "scope")
                .notBlank(kind, "kind")
                .maxLength(kind, 24, "kind")
                .enumValue(kind, AlertKind.class, "kind")
                .notBlank(period, "period")
                .maxLength(period, UsageAlert.MAX_PERIOD_LENGTH, "period")
                .notBlank(message, "message")
                .notNull(at, "at")
                .notNull(emailed, "emailed")
                .notNull(acknowledged, "acknowledged");
    }
}
