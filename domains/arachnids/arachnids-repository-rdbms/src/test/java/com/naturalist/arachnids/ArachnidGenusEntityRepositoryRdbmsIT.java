package com.naturalist.arachnids;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Locale;
import java.util.Set;

/**
 * The {@link ArachnidGenusRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the {@code arachnid_genus} row, its upward {@code family_id} FK, the locally-carried
 * {@code taxonomic_family} epithet, the {@code getByFamilyName} query, and the
 * {@code arachnid_genus_common_name} child. Requires the seeded standing DB; each test rolls back.
 */
class ArachnidGenusEntityRepositoryRdbmsIT implements ArachnidGenusRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    /**
     * The seed holds one record for this rank and the contract needs two known entities, so a
     * clearly test-only second one is inserted per test — into the mock source the contract reads
     * its expectations from and into Postgres, inside the extension's rolled-back transaction. It
     * never appears in a seed file and is never committed.
     */
    @BeforeEach
    void insertTestOnlySecondEntity() {
        ArachnidGenus entity = new ArachnidGenus(TestArachnidsIdentifiers.TestOnly.genus, TestArachnidsIdentifiers.ArachnidFamilies.Lycosidae.name, TaxonomicFamily.of("Lycosidae"), TaxonomicGenus.of("TestOnlyGenus"), new Description("test-only", "test-only", "test-only", "test-only"), Set.of());
        db.getNamed(ArachnidGenusTestEntitySource.class).insert(entity);
        repository().insert(entity);
    }

    @Override
    public ArachnidRepository.GenusRepository repository() {
        return new ArachnidGenusEntityRepositoryRdbms(rdbms.mapper(ArachnidGenusMapper.class),
                new ArachnidGenusTransaction(rdbms.mapper(ArachnidGenusMapper.class)));
    }

    /**
     * Every sized free-text column holds a value at its published maximum: {@code taxonomic_family} and
     * {@code taxonomic_genus} at {@link ArachnidGenus}'s, and the {@code arachnid_genus_common_name} columns at
     * {@link CommonName}'s. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        ArachnidGenus base = newEntity();
        ArachnidGenus widest = new ArachnidGenus(base.name(), base.familyName(),
                TaxonomicFamily.of("F" + atLength(ArachnidGenus.MAX_FAMILY_LENGTH - 1)),
                TaxonomicGenus.of("G" + atLength(ArachnidGenus.MAX_GENUS_LENGTH - 1)),
                base.description(), Set.of(widestCommonName()));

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
