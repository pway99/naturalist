package com.naturalist.plants;

import com.naturalist.ddd.Enums;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.taxonomy.OrganismFeatureAssignment;

import java.util.function.Consumer;

/**
 * Persistence view of a plant feature assignment — the kernel generic
 * {@link OrganismFeatureAssignment} keyed by {@link PlantFeatureAssignmentId}. Two uuid columns
 * store as text and are cast in SQL ({@code ::uuid}): the surrogate {@code id} and the
 * {@code feature_id}, a within-plants FK to {@code plant_feature(id)}. Because {@code plant_feature}
 * is itself a UUID entity, the feature reference is stored directly and FK-enforced — no name
 * indirection, no JOIN.
 *
 * <p>The polymorphic {@link PlantRankName} splits into a {@code rank} discriminator
 * ({@link LinealRank#name()}) plus a {@code rank_name} slug, rebuilt in-module as the
 * permit its rank names (null for a rank that names none). The {@code UNIQUE(feature_id, rank_name)} is a
 * composite constraint — enforced by the DDL only, deliberately omitted from {@code @DboSchema.unique}
 * (the validator checks single-column uniques).
 */
@DboSchema(table = "plant_feature_assignment", primaryKey = "id",
        foreignKeys = @Fk(columns = "feature_id", references = "plant_feature(id)"),
        entity = OrganismFeatureAssignment.class)
final class PlantFeatureAssignmentDbo implements Dbo {
    String id;         // the PlantFeatureAssignmentId's UUID as text; mapper casts it (::uuid)
    String featureId;  // the PlantFeatureId's UUID as text — within-plants FK, cast (::uuid)
    String rank;       // ORDER|FAMILY|GENUS|SPECIES — rankName.rank().name()
    String rankName;   // rank-name slug (polymorphic, no FK) — rankName.value()
    Integer ordinal;

    private static final Observer observer = Observer.forClass(PlantFeatureAssignmentDbo.class);

    static PlantFeatureAssignmentDbo from(
            OrganismFeatureAssignment<PlantFeatureAssignmentId, PlantFeatureId, PlantRankName> a) {
        observer.arguments("from", i -> i
                .namedEntity(a, "a"))
                .throwWhenInvalid();
        PlantFeatureAssignmentDbo d = new PlantFeatureAssignmentDbo();
        d.id = a.id().value().toString();
        d.featureId = a.featureId().value().toString();
        d.rank = a.rankName().rank().name();
        d.rankName = a.rankName().value();
        d.ordinal = a.ordinal();
        return d;
    }

    OrganismFeatureAssignment<PlantFeatureAssignmentId, PlantFeatureId, PlantRankName> toEntity() {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.state(s -> s
                .notNull(ordinal, "ordinal"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return OrganismFeatureAssignment.of(
                PlantFeatureAssignmentId.of(StoredUuids.parseOrNull(id)),
                PlantFeatureId.of(StoredUuids.parseOrNull(featureId)),
                plantRankName(),
                ordinal);
    }

    /**
     * The assigned taxon's typed name, or null when {@code rank} names no rank {@link PlantRankName}
     * accepts. Never throws: an invalid slug is handed on inside the name for the consumer to observe.
     */
    private PlantRankName plantRankName() {
        LinealRank lineal = Enums.named(LinealRank.class, rank);
        if (lineal == null) return null;
        return switch (lineal) {
            case ORDER -> PlantOrderName.of(rankName);
            case FAMILY -> PlantFamilyName.of(rankName);
            case GENUS -> PlantGenusName.of(rankName);
            case SPECIES -> PlantSpeciesName.of(rankName);
            case KINGDOM, PHYLUM, CLASS, SUBSPECIES -> null;
        };
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(StoredUuids.parseOrNull(id) != null, "id")
                .isTrue(StoredUuids.parseOrNull(featureId) != null, "featureId")
                .notBlank(rank, "rank")
                .maxLength(rank, 16, "rank")
                .enumValue(rank, LinealRank.class, "rank")
                .isTrue(PlantRankName.isPlantRank(Enums.named(LinealRank.class, rank)), "isPlantRank")
                .kebabFormat(rankName, "rankName")
                .maxLength(rankName, 64, "rankName")
                .notNull(ordinal, "ordinal");
    }
}
