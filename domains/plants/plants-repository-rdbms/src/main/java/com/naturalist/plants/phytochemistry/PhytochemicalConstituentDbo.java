package com.naturalist.plants.phytochemistry;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.plants.PlantRankName;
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
        d.name = NamedValues.value(c.name());
        d.plantRank = c.plantName().rank().name();
        d.plantName = c.plantName().value();
        d.compoundName = NamedValues.value(c.compoundName());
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
        Set<PhytochemicalRole> rolesOrNone = methodObserver.arguments(i -> i
                .notNull(roles, "roles"))
                .observe(Level.WARN)
                .whenValid(() -> roles)
                .otherwise(Set::of);
        Set<PlantTissue> tissuesOrNone = methodObserver.arguments(i -> i
                .notNull(tissues, "tissues"))
                .observe(Level.WARN)
                .whenValid(() -> tissues)
                .otherwise(Set::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new PhytochemicalConstituent(
                PhytochemicalConstituentName.of(name),
                PlantRankName.read(plantRank, plantName),
                CompoundName.of(compoundName),
                new Description(
                        descriptionPreschool,
                        descriptionElementary,
                        descriptionSecondary,
                        descriptionUniversity),
                Enums.named(PhytochemicalCategory.class, category),
                rolesOrNone,
                tissuesOrNone,
                Enums.named(InductionMode.class, induction),
                notes);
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
                .maxLength(compoundName, CompoundName.MAX_LENGTH, "compoundName")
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
