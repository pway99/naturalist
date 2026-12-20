package com.naturalist.soil;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;

import java.util.function.Consumer;

/**
 * Flat persistence view of {@link SoilProfileInfo} — a slug-identified {@code NamedEntity} whose
 * only fields are the two spatial soft-references into the zone domain. {@code zoneId} is a plain
 * UUID column (always present); {@code subZoneName} is a plain nullable slug column. Neither carries
 * a foreign key — the zone domain is a peer, resolved in the application layer.
 * {@code id} is a DB-generated {@code BIGINT IDENTITY}, the durable FK anchor, and never surfaces in
 * the domain. Fields are camelCase; MyBatis translates the snake_case columns across on read.
 */
@DboSchema(table = "soil_profile_info", primaryKey = "id", unique = {"name"}, entity = SoilProfileInfo.class)
final class SoilProfileInfoDbo implements Dbo {
    Long id;            // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String zoneId;                 // the ZoneId's UUID as text; the mapper casts it (::uuid)
    String subZoneName; // nullable

    private static final Observer observer = Observer.forClass(SoilProfileInfoDbo.class);

    static SoilProfileInfoDbo from(SoilProfileInfo profile) {
        observer.arguments("from", i -> i
                .namedEntity(profile, "profile"))
                .throwWhenInvalid();
        SoilProfileInfoDbo d = new SoilProfileInfoDbo();
        d.name = NamedValues.value(profile.name());
        d.zoneId = NamedValues.value(profile.zone()).toString();
        d.subZoneName = profile.subZoneName() == null ? null : NamedValues.value(profile.subZoneName());
        return d;
    }

    SoilProfileInfo toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new SoilProfileInfo(
                SoilProfileName.of(name),
                NamedValues.read(ZoneId.class, zoneId),
                subZoneName == null ? null : SubZoneName.of(subZoneName));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .isTrue(NamedValues.read(ZoneId.class, zoneId) != null, "zoneId")
                .maxLength(subZoneName, 64, "subZoneName");
    }
}
