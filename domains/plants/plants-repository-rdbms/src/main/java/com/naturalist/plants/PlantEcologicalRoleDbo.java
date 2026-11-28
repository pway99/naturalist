package com.naturalist.plants;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.Enums;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.taxonomy.LinealRank;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of {@link PlantEcologicalRole} — a surrogate-UUID {@code Entity} keyed by
 * {@link PlantEcologicalRoleId}. The polymorphic {@link PlantRankName} it describes splits into a
 * {@code plant_rank} discriminator plus a {@code plant_name} slug (no FK — it spans four rank
 * tables), rebuilt in-module as the permit its rank names (null for a rank that names none). The non-empty
 * {@code Set<PlantRole>} becomes the {@link PlantEcologicalRoleRoleDbo} child table, loaded in one
 * batched query and passed to {@link #toEntity(Set)}.
 *
 * <p>The {@code UNIQUE(plant_rank, plant_name)} is a composite constraint — enforced by the DDL
 * only, deliberately omitted from {@code @DboSchema.unique}.
 */
@DboSchema(table = "plant_ecological_role", primaryKey = "id", entity = PlantEcologicalRole.class)
final class PlantEcologicalRoleDbo implements Dbo {
    String id;         // the PlantEcologicalRoleId's UUID as text; mapper casts it (::uuid)
    String plantRank;  // ORDER|FAMILY|GENUS|SPECIES — plantName.rank().name()
    String plantName;  // rank-name slug (polymorphic, no FK) — plantName.value()

    private static final Observer observer = Observer.forClass(PlantEcologicalRoleDbo.class);

    static PlantEcologicalRoleDbo from(PlantEcologicalRole role) {
        observer.arguments("from", i -> i
                .namedEntity(role, "role"))
                .throwWhenInvalid();
        PlantEcologicalRoleDbo d = new PlantEcologicalRoleDbo();
        d.id = role.id().value().toString();
        d.plantRank = role.plantName().rank().name();
        d.plantName = role.plantName().value();
        return d;
    }

    PlantEcologicalRole toEntity(Set<PlantRole> roles) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.arguments(s -> s
                .notNull(roles, "roles"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new PlantEcologicalRole(
                NamedValues.read(PlantEcologicalRoleId.class, id),
                plantRankName(),
                roles);
    }

    /**
     * The described taxon's typed name, or null when {@code plantRank} names no rank
     * {@link PlantRankName} accepts. Never throws: an invalid slug is handed on inside the name for
     * the consumer to observe.
     */
    private PlantRankName plantRankName() {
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
                .isTrue(NamedValues.read(PlantEcologicalRoleId.class, id) != null, "id")
                .notBlank(plantRank, "plantRank")
                .maxLength(plantRank, 16, "plantRank")
                .enumValue(plantRank, LinealRank.class, "plantRank")
                .isTrue(PlantRankName.isPlantRank(Enums.named(LinealRank.class, plantRank)), "isPlantRank")
                .kebabFormat(plantName, "plantName")
                .maxLength(plantName, 64, "plantName");
    }
}
