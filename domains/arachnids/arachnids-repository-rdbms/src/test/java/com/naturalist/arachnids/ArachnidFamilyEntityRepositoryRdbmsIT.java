package com.naturalist.arachnids;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.taxonomy.TaxonomicFamily;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Locale;
import java.util.Set;

/**
 * The {@link ArachnidFamilyRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the {@code arachnid_family} row, its upward {@code order_id} FK (nested-selected from the order name
 * on write, JOIN-projected on read), the {@code getByOrderName} query, and the
 * {@code arachnid_family_common_name} child. Requires the seeded standing DB; each test rolls back.
 */
class ArachnidFamilyEntityRepositoryRdbmsIT implements ArachnidFamilyRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public ArachnidRepository.FamilyRepository repository() {
        return new ArachnidFamilyEntityRepositoryRdbms(rdbms.mapper(ArachnidFamilyMapper.class),
                new ArachnidFamilyTransaction(rdbms.mapper(ArachnidFamilyMapper.class)));
    }

    /**
     * Every sized free-text column holds a value at its published maximum: {@code taxonomic_family} at
     * {@link ArachnidFamily#MAX_FAMILY_LENGTH}, and the {@code arachnid_family_common_name} columns at
     * {@link CommonName}'s. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        ArachnidFamily base = newEntity();
        ArachnidFamily widest = new ArachnidFamily(base.name(), base.orderName(),
                TaxonomicFamily.of("F" + atLength(ArachnidFamily.MAX_FAMILY_LENGTH - 1)),
                base.description(), Set.of(widestCommonName()), base.huntingStrategy(), base.sightingNotes(), null);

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
