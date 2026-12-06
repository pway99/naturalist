package com.naturalist.arachnids;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Locale;
import java.util.Set;

/**
 * The {@link ArachnidSpeciesRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the bottom-of-chain {@code arachnid_species} row, its upward {@code genus_id} FK, the
 * {@code getByGenusName} / {@code getByGenusNames} queries, and the
 * {@code arachnid_species_common_name} child. Requires the seeded
 * standing DB; each test rolls back.
 */
class ArachnidSpeciesEntityRepositoryRdbmsIT implements ArachnidSpeciesRepositoryTest {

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
        ArachnidSpecies entity = new ArachnidSpecies(TestArachnidsIdentifiers.TestOnly.species, TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name, TaxonomicSpecies.of("testonly"), new Description("test-only", "test-only", "test-only", "test-only"), Set.of(), null, null);
        db.getNamed(ArachnidSpeciesTestEntitySource.class).insert(entity);
        repository().insert(entity);
    }

    @Override
    public ArachnidRepository.SpeciesRepository repository() {
        return new ArachnidSpeciesEntityRepositoryRdbms(rdbms.mapper(ArachnidSpeciesMapper.class),
                new ArachnidSpeciesTransaction(rdbms.mapper(ArachnidSpeciesMapper.class)));
    }

    /**
     * Every sized free-text column holds a value at its published maximum: {@code epithet} at
     * {@link ArachnidSpecies#MAX_EPITHET_LENGTH}, and the {@code arachnid_species_common_name} columns at
     * {@link CommonName}'s. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        ArachnidSpecies base = newEntity();
        ArachnidSpecies widest = new ArachnidSpecies(base.name(), base.genusName(),
                TaxonomicSpecies.of("s" + atLength(ArachnidSpecies.MAX_EPITHET_LENGTH - 1)),
                base.description(), Set.of(widestCommonName()), base.huntingStrategy(), base.sightingNotes());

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
