package com.naturalist.insects;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Locale;
import java.util.Set;

/**
 * The {@link InsectSpeciesRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the bottom-of-chain {@code insect_species} row, its upward {@code genus_id} FK, the
 * {@code getByGenusName} / {@code getByGenusNames} queries, and all five child tables
 * ({@code insect_species_common_name}, {@code insect_species_protected_stage},
 * {@code insect_species_habitat_zone}, {@code insect_species_habitat_layer},
 * {@code insect_species_supporting_plant}) plus the seven null-group value objects. Requires the
 * seeded standing DB; each test rolls back.
 */
class InsectSpeciesEntityRepositoryRdbmsIT implements InsectSpeciesRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public InsectRepository.SpeciesRepository repository() {
        return new InsectSpeciesEntityRepositoryRdbms(rdbms.mapper(InsectSpeciesMapper.class),
                new InsectSpeciesTransaction(rdbms.mapper(InsectSpeciesMapper.class)));
    }

    /**
     * The {@code insect_species_common_name} columns hold a {@link CommonName} at its maximum label and
     * locale lengths: the DDL widths are at least the widths it publishes. Runs in the extension's
     * rolled-back transaction.
     */
    @Test
    void insert_commonNameAtTheMaximumLength_readsBack() {
        InsectSpeciesInfo base = newEntity();
        InsectSpeciesInfo widest = new InsectSpeciesInfo(base.name(), base.genusName(), base.epithet(),
                base.description(), Set.of(widestCommonName()), base.sightingNotes(), base.placedIn(),
                base.chemicalDefense(), base.voltinism(), base.habitatProfile(), base.habitatRequirements(),
                base.gardenConnections(), base.beneficialProfile(), base.ecologicalSignificance(), null);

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
