package com.naturalist.chemistry.compound;

import com.naturalist.RandomValue;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link DepictionEntityRepositoryTest} behavioral contract re-run against real Postgres —
 * covers the surrogate-UUID key, the compound FK resolution (nested-select / JOIN), and the
 * getByCompoundName / getAllDepictedCompoundNames lookups. Requires the seeded standing DB.
 */
class DepictionEntityRepositoryRdbmsIT implements DepictionEntityRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public CompoundRepository.DepictionRepository repository() {
        return new DepictionEntityRepositoryRdbms(rdbms.mapper(DepictionMapper.class));
    }

    /**
     * The SMILES column holds a value at {@link CompoundDepiction#MAX_SMILES_LENGTH}: the DDL width
     * is at least the width the entity publishes. Urea is the one catalogued compound with no
     * depiction yet (see {@code newEntity}). Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        CompoundDepiction widest = new CompoundDepiction(
                DepictionId.create(),
                CompoundName.of("urea"),
                atLength(CompoundDepiction.MAX_SMILES_LENGTH),
                RandomValue.string());

        repository().insert(widest);

        assertEntityEquals(repository().getByName(widest.id()).orElseThrow(), widest);
    }

    /** A unique value of exactly {@code length} characters. */
    private static String atLength(Integer length) {
        String unique = RandomValue.string();
        return unique.length() >= length
                ? unique.substring(0, length)
                : unique + "a".repeat(length - unique.length());
    }
}
