package com.naturalist.garden;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.plants.PlantFamilyName;
import com.naturalist.plants.PlantGenusName;
import com.naturalist.plants.PlantOrderName;
import com.naturalist.plants.PlantRankName;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.cultivar.CultivarName;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;

import java.time.LocalDate;
import java.util.function.Consumer;

/**
 * Flat persistence view of {@link Planting} — a surrogate-UUID {@code Entity} with no owned children and
 * no foreign keys. Its {@code plantName} is a nullable polymorphic {@link PlantRankName} stored as a
 * {@code plant_rank} discriminator + {@code plant_name} slug (no FK; rebuilt in-module by a
 * non-throwing rank switch). The cultivar and sub-zone references are plain
 * slug columns and the zone a plain UUID column (cross-domain, no FK). The uuid {@code id} travels as text with a
 * {@code ::uuid} cast; {@code LocalDate}s use MyBatis's built-in handler.
 */
@DboSchema(table = "planting", primaryKey = "id", entity = Planting.class)
final class PlantingDbo implements Dbo {
    String id;
    String plantRank;      // nullable
    String plantName;      // nullable
    String cultivarName;   // nullable
    String zoneId;         // the ZoneId's UUID as text; the mapper casts it (::uuid)
    String subZoneName;    // nullable
    Integer plantCount;    // nullable
    LocalDate plantedDate;
    LocalDate removedDate; // nullable
    String notes;          // nullable

    private static final Observer observer = Observer.forClass(PlantingDbo.class);

    static PlantingDbo from(Planting planting) {
        observer.arguments("from", i -> i
                .namedEntity(planting, "planting"))
                .throwWhenInvalid();
        PlantingDbo d = new PlantingDbo();
        d.id = NamedValues.value(planting.id()).toString();
        if (planting.plantName() != null) {
            d.plantRank = planting.plantName().rank().name();
            d.plantName = planting.plantName().value();
        }
        d.cultivarName = planting.cultivarName() == null ? null : NamedValues.value(planting.cultivarName());
        d.zoneId = NamedValues.value(planting.zone()).toString();
        d.subZoneName = planting.subZoneName() == null ? null : NamedValues.value(planting.subZoneName());
        d.plantCount = planting.plantCount();
        d.plantedDate = planting.plantedDate();
        d.removedDate = planting.removedDate();
        d.notes = planting.notes();
        return d;
    }

    Planting toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new Planting(
                NamedValues.read(PlantingId.class, id),
                plantRankName(),
                cultivarName == null ? null : CultivarName.of(cultivarName),
                NamedValues.read(ZoneId.class, zoneId),
                subZoneName == null ? null : SubZoneName.of(subZoneName),
                plantCount,
                plantedDate,
                removedDate,
                notes);
    }

    /**
     * The planting's typed plant name, or null when no plant is stored or {@code plantRank} names no
     * rank {@link PlantRankName} accepts. Never throws: a non-kebab slug is handed on inside the name for
     * the consumer to observe.
     */
    private PlantRankName plantRankName() {
        if (plantName == null) return null;
        LinealRank rank = Enums.named(LinealRank.class, plantRank);
        if (rank == null) return null;
        return switch (rank) {
            case ORDER -> PlantOrderName.of(plantName);
            case FAMILY -> PlantFamilyName.of(plantName);
            case GENUS -> PlantGenusName.of(plantName);
            case SPECIES -> PlantSpeciesName.of(plantName);
            case KINGDOM, PHYLUM, CLASS, SUBSPECIES -> null;
        };
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(PlantingId.class, id) != null, "idIsUuid")
                .maxLength(plantRank, 16, "plantRank")
                .whenNotNull(plantRank, r -> r.isTrue(PlantRankName.isPlantRank(Enums.named(LinealRank.class, plantRank)), "isPlantRank"))
                .isTrue((plantRank == null) == (plantName == null), "plantRankWithPlantName")
                .whenNotNull(plantName, n -> n.kebabFormat(plantName, "plantName"))
                .maxLength(plantName, 64, "plantName")
                .whenNotNull(cultivarName, n -> n.kebabFormat(cultivarName, "cultivarName"))
                .maxLength(cultivarName, 64, "cultivarName")
                .isTrue(NamedValues.read(ZoneId.class, zoneId) != null, "zoneId")
                .whenNotNull(subZoneName, n -> n.kebabFormat(subZoneName, "subZoneName"))
                .maxLength(subZoneName, 64, "subZoneName")
                .notNull(plantedDate, "plantedDate");
    }
}
