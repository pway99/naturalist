package com.naturalist.plants;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.taxonomy.TaxonomicFamily;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Locale;
import java.util.Set;

/**
 * The {@link PlantFamilyRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the {@code plant_family} row, its upward {@code order_id} FK (nested-selected from the order name
 * on write, JOIN-projected on read), the {@code getByOrderName} query, and the
 * {@code plant_family_common_name} child. Requires the seeded standing DB; each test rolls back.
 */
class PlantFamilyEntityRepositoryRdbmsIT implements PlantFamilyRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public PlantRepository.FamilyRepository repository() {
        return new PlantFamilyEntityRepositoryRdbms(rdbms.mapper(PlantFamilyMapper.class),
                new PlantFamilyTransaction(rdbms.mapper(PlantFamilyMapper.class)));
    }

    /**
     * Every sized free-text column holds a value at its published maximum: {@code taxonomic_family} at
     * {@link PlantFamily#MAX_FAMILY_LENGTH}, and the {@code plant_family_common_name} columns at
     * {@link CommonName}'s. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        PlantFamily base = newEntity();
        PlantFamily widest = new PlantFamily(base.name(), base.orderName(),
                TaxonomicFamily.of("F" + atLength(PlantFamily.MAX_FAMILY_LENGTH - 1)),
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
