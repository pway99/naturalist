package com.naturalist.plants;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Locale;
import java.util.Set;

/**
 * The {@link PlantGenusRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the {@code plant_genus} row, its upward {@code family_id} FK, the locally-carried
 * {@code taxonomic_family} epithet, the {@code getByFamilyName} query, and the
 * {@code plant_genus_common_name} child. Requires the seeded standing DB; each test rolls back.
 */
class PlantGenusEntityRepositoryRdbmsIT implements PlantGenusRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public PlantRepository.GenusRepository repository() {
        return new PlantGenusEntityRepositoryRdbms(rdbms.mapper(PlantGenusMapper.class),
                new PlantGenusTransaction(rdbms.mapper(PlantGenusMapper.class)));
    }

    /**
     * Every sized free-text column holds a value at its published maximum: {@code taxonomic_family} and
     * {@code taxonomic_genus} at {@link PlantGenus}'s, and the {@code plant_genus_common_name} columns at
     * {@link CommonName}'s. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        PlantGenus base = newEntity();
        PlantGenus widest = new PlantGenus(base.name(), base.familyName(),
                TaxonomicFamily.of("F" + atLength(PlantGenus.MAX_FAMILY_LENGTH - 1)),
                TaxonomicGenus.of("G" + atLength(PlantGenus.MAX_GENUS_LENGTH - 1)),
                base.description(), Set.of(widestCommonName()), null);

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
