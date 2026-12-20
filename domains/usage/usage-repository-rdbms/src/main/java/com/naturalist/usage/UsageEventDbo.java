package com.naturalist.usage;

import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * Flat persistence view of {@link UsageEvent} — an append-only identification event, a surrogate-UUID
 * {@code Entity} with no foreign keys. {@code counterName} and {@code naturalist} are soft slugs.
 */
@DboSchema(table = "usage_event", primaryKey = "id", entity = UsageEvent.class)
final class UsageEventDbo implements Dbo {
    String id;
    String counterName;
    String naturalist;
    Instant instant;

    private static final Observer observer = Observer.forClass(UsageEventDbo.class);

    static UsageEventDbo from(UsageEvent event) {
        observer.arguments("from", i -> i.namedEntity(event, "event")).throwWhenInvalid();
        UsageEventDbo d = new UsageEventDbo();
        d.id = NamedValues.value(event.id()).toString();
        d.counterName = NamedValues.value(event.counterName());
        d.naturalist = NamedValues.value(event.naturalist());
        d.instant = event.instant();
        return d;
    }

    UsageEvent toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new UsageEvent(
                NamedValues.read(UsageEventId.class, id),
                UsageCounterName.of(counterName),
                NaturalistName.of(naturalist),
                instant);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .isTrue(NamedValues.read(UsageEventId.class, id) != null, "idIsUuid")
                .kebabFormat(counterName, "counterName")
                .maxLength(counterName, 64, "counterName")
                .kebabFormat(naturalist, "naturalist")
                .maxLength(naturalist, 64, "naturalist")
                .notNull(instant, "instant");
    }
}
