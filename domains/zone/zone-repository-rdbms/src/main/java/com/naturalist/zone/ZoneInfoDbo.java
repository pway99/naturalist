package com.naturalist.zone;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.util.function.Consumer;

/**
 * Flat persistence view of {@link ZoneInfo} — an {@code Entity} keyed by its UUIDv7 {@code zone_id}, the unique
 * domain key other domains hold; the numeric {@code id} is the FK anchor {@code sub_zone} points at and never
 * surfaces in the domain. The zone's name (its title) is stored in the {@code title} column. Fields are camelCase;
 * MyBatis translates the snake_case columns across on read.
 */
@DboSchema(table = "zone_info", primaryKey = "id", unique = {"zone_id"}, entity = ZoneInfo.class)
final class ZoneInfoDbo implements Dbo {
    Long id;      // numeric identity anchor (BIGINT IDENTITY); never surfaces in the domain
    String zoneId;  // the ZoneId's UUID as text; the mapper casts it (::uuid)
    String title;   // the zone's name
    String type;
    String ownerName;  // the owning naturalist's slug
    String sharing;

    private static final Observer observer = Observer.forClass(ZoneInfoDbo.class);

    static ZoneInfoDbo from(ZoneInfo zoneInfo) {
        observer.arguments("from", i -> i
                .namedEntity(zoneInfo, "zoneInfo"))
                .throwWhenInvalid();
        ZoneInfoDbo d = new ZoneInfoDbo();
        d.zoneId = NamedValues.value(zoneInfo.id()).toString();
        d.title = NamedValues.value(zoneInfo.name());
        d.type = zoneInfo.type().name();
        d.ownerName = NamedValues.value(zoneInfo.owner());
        d.sharing = zoneInfo.sharing().name();
        return d;
    }

    ZoneInfo toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new ZoneInfo(NamedValues.read(ZoneId.class, zoneId), ZoneName.of(title), Enums.named(ZoneType.class, type),
                NaturalistName.of(ownerName), Enums.named(ZoneSharing.class, sharing));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(ZoneId.class, zoneId) != null, "zoneId")
                .notBlank(title, "title")
                .maxLength(title, 64, "title")
                .notBlank(type, "type")
                .enumValue(type, ZoneType.class, "type")
                .maxLength(type, 16, "type")
                .notBlank(ownerName, "ownerName")
                .maxLength(ownerName, NaturalistName.MAX_LENGTH, "ownerName")
                .notBlank(sharing, "sharing")
                .enumValue(sharing, ZoneSharing.class, "sharing")
                .maxLength(sharing, 16, "sharing");
    }
}
