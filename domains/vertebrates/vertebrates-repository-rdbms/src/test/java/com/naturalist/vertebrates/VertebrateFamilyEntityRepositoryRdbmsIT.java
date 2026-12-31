package com.naturalist.vertebrates;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.taxonomy.TaxonomicFamily;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

/**
 * The {@link VertebrateFamilyRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the {@code vertebrate_family} row, its upward {@code order_id} FK (nested-selected from the order name
 * on write, JOIN-projected on read), the {@code getByOrderName} query, and the
 * {@code vertebrate_family_common_name} child. Requires the seeded standing DB; each test rolls back.
 */
class VertebrateFamilyEntityRepositoryRdbmsIT implements VertebrateFamilyRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public VertebrateRepository.FamilyRepository repository() {
        return new VertebrateFamilyEntityRepositoryRdbms(rdbms.mapper(VertebrateFamilyMapper.class),
                new VertebrateFamilyTransaction(rdbms.mapper(VertebrateFamilyMapper.class)));
    }

    /**
     * Every sized free-text column holds a value at its published maximum: {@code taxonomic_family} at
     * {@link VertebrateFamily#MAX_FAMILY_LENGTH}, and the {@code vertebrate_family_common_name} columns at
     * {@link CommonName}'s. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        VertebrateFamily base = newEntity();
        VertebrateFamily widest = new VertebrateFamily(base.name(), base.orderName(),
                TaxonomicFamily.of("F" + atLength(VertebrateFamily.MAX_FAMILY_LENGTH - 1)),
                base.description(), Set.of(widestCommonName()), base.placedIn(), null);

        repository().insert(widest);

        assertEntityEquals(repository().getByName(widest.name()).orElseThrow(), widest);
    }

    /** A common name as long as the column holds. */
    private static CommonName widestCommonName() {
        return CommonName.of(atLength(CommonName.MAX_LENGTH));
    }

    /** A unique value of exactly {@code length} characters. */
    private static String atLength(Integer length) {
        String unique = RandomValue.string();
        return unique.length() >= length
                ? unique.substring(0, length)
                : unique + "a".repeat(length - unique.length());
    }
}
