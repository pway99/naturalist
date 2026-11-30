package com.naturalist.plants.cultivar;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.plants.PlantSpeciesName;

import java.util.function.Consumer;

/**
 * Flat persistence view of {@link Cultivar} — a slug-identified {@code NamedEntity} whose only
 * owned value object is the four-level Durrell {@link Description} (flattened onto four NOT NULL
 * columns). Its one reference, the species FK, follows the name-carrying rule of
 * {@code docs/rdbms-key-management.md}: this DBO holds the referenced {@code PlantSpecies} slug in
 * {@link #plantName}, the mapper JOINs {@code plant_species} to project it on read, and
 * nested-selects the numeric {@code plant_species_id} from the slug on write. The three enums
 * store via {@code .name()} and reconstruct via {@code Enums.named}, which maps null and any
 * unrecognised name to null.
 *
 * <p>Fields are camelCase; MyBatis translates the snake_case columns across on read
 * ({@code common_name} → {@code commonName}); the projected {@code plant_name} alias maps to
 * {@link #plantName}.
 */
@DboSchema(table = "cultivar", primaryKey = "id", unique = {"name"},
        foreignKeys = @Fk(columns = "plant_species_id", references = "plant_species(id)"),
        entity = Cultivar.class)
final class CultivarDbo implements Dbo {
    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String plantName;     // referenced PlantSpecies slug: JOIN projection (read) / nested-select key (write)
    String commonName;
    String varietyType;
    String fruitType;     // nullable
    String seedSavingPolicy;
    String seedSource;    // nullable
    String gardenNotes;   // nullable
    String descriptionPreschool;
    String descriptionElementary;
    String descriptionSecondary;
    String descriptionUniversity;

    private static final Observer observer = Observer.forClass(CultivarDbo.class);

    static CultivarDbo from(Cultivar c) {
        observer.arguments("from", i -> i
                .namedEntity(c, "c"))
                .throwWhenInvalid();
        CultivarDbo d = new CultivarDbo();
        d.name = NamedValues.value(c.name());
        d.plantName = NamedValues.value(c.plantName());
        d.commonName = c.commonName();
        d.varietyType = c.varietyType().name();
        d.fruitType = c.fruitType() == null ? null : c.fruitType().name();
        d.seedSavingPolicy = c.seedSavingPolicy().name();
        d.seedSource = c.seedSource();
        d.gardenNotes = c.gardenNotes();
        Description desc = c.description();
        d.descriptionPreschool = desc.preschool();
        d.descriptionElementary = desc.elementary();
        d.descriptionSecondary = desc.secondary();
        d.descriptionUniversity = desc.university();
        return d;
    }

    Cultivar toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new Cultivar(
                CultivarName.of(name),
                PlantSpeciesName.of(plantName),
                commonName,
                new Description(
                        descriptionPreschool,
                        descriptionElementary,
                        descriptionSecondary,
                        descriptionUniversity),
                Enums.named(VarietyType.class, varietyType),
                Enums.named(FruitType.class, fruitType),
                Enums.named(SeedSavingPolicy.class, seedSavingPolicy),
                seedSource,
                gardenNotes);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .kebabFormat(plantName, "plantName")
                .notBlank(commonName, "commonName")
                .maxLength(commonName, Cultivar.MAX_COMMON_NAME_LENGTH, "commonName")
                .notBlank(varietyType, "varietyType")
                .maxLength(varietyType, 32, "varietyType")
                .enumValue(varietyType, VarietyType.class, "varietyType")
                .enumValue(fruitType, FruitType.class, "fruitType")
                .notBlank(seedSavingPolicy, "seedSavingPolicy")
                .maxLength(seedSavingPolicy, 32, "seedSavingPolicy")
                .enumValue(seedSavingPolicy, SeedSavingPolicy.class, "seedSavingPolicy")
                .notBlank(descriptionPreschool, "descriptionPreschool")
                .notBlank(descriptionElementary, "descriptionElementary")
                .notBlank(descriptionSecondary, "descriptionSecondary")
                .notBlank(descriptionUniversity, "descriptionUniversity");
    }
}
