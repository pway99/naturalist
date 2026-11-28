package com.naturalist.plants.phytochemistry;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.ddd.Enums;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.plants.PlantFamilyName;
import com.naturalist.plants.PlantGenusName;
import com.naturalist.plants.PlantOrderName;
import com.naturalist.plants.PlantRankName;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.phytochemistry.role.PhytochemicalRole;
import com.naturalist.taxonomy.LinealRank;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of the {@link PhytochemicalConstituent} link entity. The 1:1 owned
 * {@link Description} flattens onto four NOT NULL columns; the two multi-valued members
 * ({@code Set<PhytochemicalRole>}, {@code Set<PlantTissue>}) become child tables
 * ({@link PhytochemicalConstituentRoleDbo}, {@link PhytochemicalConstituentTissueDbo}),
 * so the adapter loads the child rows and passes them to {@link #toEntity(Set, Set)}.
 *
 * <p>Both cross-reference slugs are plain columns with NO FK: {@code plant_name} is a
 * polymorphic rank reference (order/family/genus/species — four tables, so no single FK
 * target) split into {@code plant_rank} (the {@link LinealRank} rung) + {@code plant_name}
 * (the slug); {@code compound_name} is the chemistry {@code Compound} slug, cross-domain.
 * The {@code PhytochemicalConstituentName} slug encodes both sides of the link and is up to
 * 129 chars ({@code <plant-slug>-<compound-slug>}), wider than the usual 64.
 *
 * <p>Fields are camelCase; MyBatis translates the snake_case columns across on read
 * ({@code plant_rank} -> {@code plantRank}).
 */
@DboSchema(table = "phytochemical_constituent", primaryKey = "id", unique = {"name"},
        entity = PhytochemicalConstituent.class)
final class PhytochemicalConstituentDbo implements Dbo {
    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String plantRank;     // LinealRank name — ORDER|FAMILY|GENUS|SPECIES
    String plantName;     // polymorphic rank-reference slug (no FK)
    String compoundName;  // chemistry compound slug (no FK)
    String category;      // PhytochemicalCategory name
    String induction;     // InductionMode name
    String notes;         // nullable
    String descriptionPreschool;
    String descriptionElementary;
    String descriptionSecondary;
    String descriptionUniversity;

    private static final Observer observer = Observer.forClass(PhytochemicalConstituentDbo.class);

    static PhytochemicalConstituentDbo from(PhytochemicalConstituent c) {
        observer.arguments("from", i -> i
                .namedEntity(c, "c"))
                .throwWhenInvalid();
        PhytochemicalConstituentDbo d = new PhytochemicalConstituentDbo();
        d.name = c.name().value();
        d.plantRank = c.plantName().rank().name();
        d.plantName = c.plantName().value();
        d.compoundName = c.compoundName().value();
        d.category = c.category().name();
        d.induction = c.induction().name();
        d.notes = c.notes();
        Description desc = c.description();
        d.descriptionPreschool = desc.preschool();
        d.descriptionElementary = desc.elementary();
        d.descriptionSecondary = desc.secondary();
        d.descriptionUniversity = desc.university();
        return d;
    }

    /** Reassembles the entity from this parent row plus its two child-table member sets. */
    PhytochemicalConstituent toEntity(Set<PhytochemicalRole> roles, Set<PlantTissue> tissues) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.arguments(s -> s
                .notNull(roles, "roles")
                .notNull(tissues, "tissues"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new PhytochemicalConstituent(
                PhytochemicalConstituentName.of(name),
                plantRankName(),
                CompoundName.of(compoundName),
                new Description(
                        descriptionPreschool,
                        descriptionElementary,
                        descriptionSecondary,
                        descriptionUniversity),
                Enums.named(PhytochemicalCategory.class, category),
                roles,
                tissues,
                Enums.named(InductionMode.class, induction),
                notes);
    }

    /**
     * The producing taxon's typed name, or null when {@code plantRank} names no rank {@link PlantRankName}
     * accepts. Never throws: an invalid slug is handed on inside the name for the consumer to observe.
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
                .kebabFormat(name, "name")
                .maxLength(name, 129, "name")
                .notBlank(plantRank, "plantRank")
                .maxLength(plantRank, 16, "plantRank")
                .enumValue(plantRank, LinealRank.class, "plantRank")
                .isTrue(PlantRankName.isPlantRank(Enums.named(LinealRank.class, plantRank)), "isPlantRank")
                .kebabFormat(plantName, "plantName")
                .maxLength(plantName, 64, "plantName")
                .kebabFormat(compoundName, "compoundName")
                .maxLength(compoundName, 96, "compoundName")
                .notBlank(category, "category")
                .maxLength(category, 48, "category")
                .enumValue(category, PhytochemicalCategory.class, "category")
                .notBlank(induction, "induction")
                .maxLength(induction, 32, "induction")
                .enumValue(induction, InductionMode.class, "induction")
                .notBlank(descriptionPreschool, "descriptionPreschool")
                .notBlank(descriptionElementary, "descriptionElementary")
                .notBlank(descriptionSecondary, "descriptionSecondary")
                .notBlank(descriptionUniversity, "descriptionUniversity");
    }
}
