package com.naturalist.plants.heritage;

import com.naturalist.RandomValue;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link PlantSeedLineageRepositoryTest} behavioral contract re-run against real Postgres —
 * exercises the {@code cultivar} FK join, the flattened {@code provenance_*} columns, and the
 * reverse getByCultivarName lookup. Requires the seeded standing DB; each test rolls back.
 */
class SeedLineageEntityRepositoryRdbmsIT implements PlantSeedLineageRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public SeedLineageRepository repository() {
        return new SeedLineageEntityRepositoryRdbms(rdbms.mapper(SeedLineageMapper.class));
    }

    /**
     * The {@code seed_lineage.provenance_*} text columns hold a {@link Provenance} at its maximum
     * originator and origin-location lengths: the DDL widths are at least the widths it publishes.
     * Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        SeedLineage base = newEntity();
        Provenance widestProvenance = new Provenance(
                atLength(Provenance.MAX_ORIGINATOR_LENGTH),
                atLength(Provenance.MAX_ORIGIN_LOCATION_LENGTH),
                base.provenance().estimatedGenerations(),
                base.provenance().sourceNotes());
        SeedLineage widest = new SeedLineage(base.name(), base.cultivarName(), widestProvenance,
                base.description(), base.adaptationStartYear(), base.selectionCriteria(), base.notes());

        repository().insert(widest);

        assertEntityEquals(repository().getByName(widest.name()).orElseThrow(), widest);
    }

    /** A unique value of exactly {@code length} characters. */
    private static String atLength(Integer length) {
        String unique = RandomValue.string();
        return unique.length() >= length
                ? unique.substring(0, length)
                : unique + "a".repeat(length - unique.length());
    }
}
