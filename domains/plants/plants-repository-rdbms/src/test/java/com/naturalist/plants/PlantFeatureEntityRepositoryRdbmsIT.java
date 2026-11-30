package com.naturalist.plants;

import com.naturalist.RandomValue;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link PlantFeatureRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the surrogate-UUID key and the single-column {@code value} unique constraint. Requires the seeded
 * standing DB; each test rolls back.
 */
class PlantFeatureEntityRepositoryRdbmsIT implements PlantFeatureRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public PlantRepository.FeatureRepository repository() {
        return new PlantFeatureEntityRepositoryRdbms(rdbms.mapper(PlantFeatureMapper.class));
    }

    /**
     * The {@code plant_feature.value} column holds a field mark at {@link PlantFeature#MAX_VALUE_LENGTH}:
     * the DDL width is at least the width the entity publishes. Runs in the extension's rolled-back
     * transaction.
     */
    @Test
    void insert_valueAtTheMaximumLength_readsBack() {
        PlantFeature widest = new PlantFeature(PlantFeatureId.create(), atLength(PlantFeature.MAX_VALUE_LENGTH));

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
