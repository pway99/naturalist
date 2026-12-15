package com.naturalist.zone;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.util.function.Consumer;

/**
 * Flat persistence view of {@link ZoneInfo} — a slug-identified {@code NamedEntity}; the slug is the
 * unique natural key and the numeric {@code id} is the FK anchor {@code sub_zone} points at. Fields are camelCase; MyBatis translates
 * the snake_case columns across on read.
 */
@DboSchema(table = "zone_info", primaryKey = "id", unique = {"name"}, entity = ZoneInfo.class)
final class ZoneInfoDbo implements Dbo {
    Long id;      // numeric identity anchor (BIGINT IDENTITY); never surfaces in the domain
    String name;
    String title;
    String type;

    private static final Observer observer = Observer.forClass(ZoneInfoDbo.class);

    static ZoneInfoDbo from(ZoneInfo zoneInfo) {
        observer.arguments("from", i -> i
                .namedEntity(zoneInfo, "zoneInfo"))
                .throwWhenInvalid();
        ZoneInfoDbo d = new ZoneInfoDbo();
        d.name = NamedValues.value(zoneInfo.name());
        d.title = NamedValues.value(zoneInfo.title());
        d.type = zoneInfo.type().name();
        return d;
    }

    ZoneInfo toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new ZoneInfo(ZoneId.of(name), ZoneName.of(title), Enums.named(ZoneType.class, type));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .notBlank(title, "title")
                .maxLength(title, 64, "title")
                .notBlank(type, "type")
                .enumValue(type, ZoneType.class, "type")
                .maxLength(type, 16, "type");
    }
}
