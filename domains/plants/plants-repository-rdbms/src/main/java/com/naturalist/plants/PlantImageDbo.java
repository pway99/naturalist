package com.naturalist.plants;

import com.naturalist.ddd.NamedValues;
import com.naturalist.data.FileName;
import com.naturalist.ddd.Enums;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.taxonomy.LinealRank;

import java.util.function.Consumer;

/**
 * Persistence view of a plant {@link OrganismImage} — a surrogate-UUID {@code Entity} keyed by
 * {@link PlantImageId}. Its {@code parentName} is a polymorphic {@link PlantRankName} stored as a
 * {@code parent_rank} discriminator + {@code parent_name} slug (no FK — spans four rank tables) and
 * rebuilt in-module. {@code observationId} is a nullable within-plants FK to {@code plant_observation}
 * (a surrogate-UUID entity), stored as the uuid directly. Uuid columns travel as text with a
 * {@code ::uuid} cast (no MyBatis UUID handler).
 */
@DboSchema(table = "plant_image", primaryKey = "id",
        foreignKeys = @Fk(columns = "observation_id", references = "plant_observation(id)"),
        entity = OrganismImage.class)
final class PlantImageDbo implements Dbo {
    String id;             // the PlantImageId's UUID as text
    String parentRank;     // ORDER|FAMILY|GENUS|SPECIES
    String parentName;     // rank-name slug (polymorphic, no FK)
    java.time.Instant dateAdded;
    String resourceName;   // FileName value (filename only)
    String observationId;  // nullable FK to plant_observation(id)

    private static final Observer observer = Observer.forClass(PlantImageDbo.class);

    static PlantImageDbo from(OrganismImage<PlantImageId, PlantObservationId, PlantRankName> img) {
        observer.arguments("from", i -> i
                .namedEntity(img, "img"))
                .throwWhenInvalid();
        PlantImageDbo d = new PlantImageDbo();
        d.id = img.id().value().toString();
        d.parentRank = img.parentName().rank().name();
        d.parentName = img.parentName().value();
        d.dateAdded = img.dateAdded();
        d.resourceName = img.resourceName().value();
        d.observationId = img.observationId() == null ? null : img.observationId().value().toString();
        return d;
    }

    OrganismImage<PlantImageId, PlantObservationId, PlantRankName> toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new OrganismImage<>(
                NamedValues.read(PlantImageId.class, id),
                parentRankName(),
                dateAdded,
                FileName.of(resourceName),
                NamedValues.read(PlantObservationId.class, observationId));
    }

    /**
     * The pictured taxon's typed name, or null when {@code parentRank} names no rank {@link PlantRankName}
     * accepts. Never throws: an invalid slug is handed on inside the name for the consumer to observe.
     */
    private PlantRankName parentRankName() {
        LinealRank rank = Enums.named(LinealRank.class, parentRank);
        if (rank == null) return null;
        return switch (rank) {
            case ORDER -> PlantOrderName.of(parentName);
            case FAMILY -> PlantFamilyName.of(parentName);
            case GENUS -> PlantGenusName.of(parentName);
            case SPECIES -> PlantSpeciesName.of(parentName);
            case KINGDOM, PHYLUM, CLASS, SUBSPECIES -> null;
        };
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(PlantImageId.class, id) != null, "id")
                .notBlank(parentRank, "parentRank")
                .maxLength(parentRank, 16, "parentRank")
                .enumValue(parentRank, LinealRank.class, "parentRank")
                .isTrue(PlantRankName.isPlantRank(Enums.named(LinealRank.class, parentRank)), "isPlantRank")
                .kebabFormat(parentName, "parentName")
                .maxLength(parentName, 64, "parentName")
                .notNull(dateAdded, "dateAdded")
                .notBlank(resourceName, "resourceName")
                .maxLength(resourceName, 255, "resourceName")
                .whenNotNull(observationId, o -> o
                        .isTrue(NamedValues.read(PlantObservationId.class, observationId) != null, "observationId"));
    }
}
