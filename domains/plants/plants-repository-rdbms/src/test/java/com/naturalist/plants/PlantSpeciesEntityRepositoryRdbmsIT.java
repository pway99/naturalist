package com.naturalist.plants;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Locale;
import java.util.Set;

/**
 * The {@link PlantSpeciesRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the bottom-of-chain {@code plant_species} row, its upward {@code genus_id} FK, the
 * {@code getByGenusName} / {@code getByGenusNames} queries, and both child tables
 * ({@code plant_species_common_name}, {@code plant_species_native_bioregion}). Requires the seeded
 * standing DB; each test rolls back.
 */
class PlantSpeciesEntityRepositoryRdbmsIT implements PlantSpeciesRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public PlantRepository.SpeciesRepository repository() {
        return new PlantSpeciesEntityRepositoryRdbms(rdbms.mapper(PlantSpeciesMapper.class),
                new PlantSpeciesTransaction(rdbms.mapper(PlantSpeciesMapper.class)));
    }

    /**
     * Every sized free-text column holds a value at its published maximum: {@code epithet} at
     * {@link PlantSpecies#MAX_EPITHET_LENGTH}, and the {@code plant_species_common_name} columns at
     * {@link CommonName}'s. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        PlantSpecies base = newEntity();
        PlantSpecies widest = new PlantSpecies(base.name(), base.genusName(),
                TaxonomicSpecies.of("s" + atLength(PlantSpecies.MAX_EPITHET_LENGTH - 1)),
                base.description(), base.growthHabit(), base.lifeCycle(), base.nativeBioregions(),
                Set.of(widestCommonName()), null);

        repository().insert(widest);

        assertEntityEquals(repository().getByName(widest.name()).orElseThrow(), widest);
    }

    /**
     * A common name whose label and BCP-47 tag are both at {@link CommonName}'s maximum lengths; the
     * tag is English plus private-use subtags, so it round-trips through {@link Locale}.
     */
    private static CommonName widestCommonName() {
        return CommonName.of(
                atLength(CommonName.MAX_LABEL_LENGTH),
                Locale.forLanguageTag("en-x-aaaaaaaa-aaaaaaaa-aaaaaaaa-aaa"));
    }

    /** A unique value of exactly {@code length} characters. */
    private static String atLength(Integer length) {
        String unique = RandomValue.string();
        return unique.length() >= length
                ? unique.substring(0, length)
                : unique + "a".repeat(length - unique.length());
    }
}
