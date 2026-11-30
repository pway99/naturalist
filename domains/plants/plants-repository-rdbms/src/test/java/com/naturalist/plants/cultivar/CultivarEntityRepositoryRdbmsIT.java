package com.naturalist.plants.cultivar;

import com.naturalist.RandomValue;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link PlantCultivarRepositoryTest} behavioral contract re-run against real Postgres —
 * exercises the {@code plant_species} FK join, the enum columns, and the reverse getByPlantName
 * lookup. Requires the seeded standing DB; each test rolls back.
 */
class CultivarEntityRepositoryRdbmsIT implements PlantCultivarRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public CultivarRepository repository() {
        return new CultivarEntityRepositoryRdbms(rdbms.mapper(CultivarMapper.class));
    }

    /**
     * The {@code cultivar.common_name} column holds a value at {@link Cultivar#MAX_COMMON_NAME_LENGTH}:
     * the DDL width is at least the width the entity publishes. Runs in the extension's rolled-back
     * transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        Cultivar base = newEntity();
        Cultivar widest = new Cultivar(base.name(), base.plantName(),
                atLength(Cultivar.MAX_COMMON_NAME_LENGTH), base.description(), base.varietyType(),
                base.fruitType(), base.seedSavingPolicy(), base.seedSource(), base.gardenNotes());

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
