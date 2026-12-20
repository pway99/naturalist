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
 * Flat persistence view of {@link UsageCounter} — an editable budget rule, a surrogate-UUID {@code Entity}
 * with no owned children and no foreign keys. {@code counterName} is a soft activity slug. The logical key
 * {@code (counter_name, scope, window_kind)} is a DDL-only composite UNIQUE. {@code limit} is a reserved
 * word, so the column is {@code limit_value}.
 */
@DboSchema(table = "usage_counter", primaryKey = "id", entity = UsageCounter.class)
final class UsageCounterDbo implements Dbo {
    String id;
    String counterName;
    String scope;
    String windowKind;
    Instant since;      // nullable
    Integer limitValue;
    Boolean active;

    private static final Observer observer = Observer.forClass(UsageCounterDbo.class);

    static UsageCounterDbo from(UsageCounter counter) {
        observer.arguments("from", i -> i.namedEntity(counter, "counter")).throwWhenInvalid();
        UsageCounterDbo d = new UsageCounterDbo();
        d.id = NamedValues.value(counter.id()).toString();
        d.counterName = NamedValues.value(counter.counterName());
        d.scope = counter.scope().name();
        d.windowKind = counter.windowKind().name();
        d.since = counter.since();
        d.limitValue = counter.limit();
        d.active = counter.active();
        return d;
    }

    UsageCounter toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new UsageCounter(
                NamedValues.read(UsageCounterId.class, id),
                UsageCounterName.of(counterName),
                Enums.named(UsageScope.class, scope),
                Enums.named(WindowKind.class, windowKind),
                since,
                limitValue,
                active);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .isTrue(NamedValues.read(UsageCounterId.class, id) != null, "idIsUuid")
                .kebabFormat(counterName, "counterName")
                .maxLength(counterName, 64, "counterName")
                .notBlank(scope, "scope")
                .maxLength(scope, 24, "scope")
                .enumValue(scope, UsageScope.class, "scope")
                .notBlank(windowKind, "windowKind")
                .maxLength(windowKind, 24, "windowKind")
                .enumValue(windowKind, WindowKind.class, "windowKind")
                .notNull(limitValue, "limitValue")
                .notNull(active, "active");
    }
}
