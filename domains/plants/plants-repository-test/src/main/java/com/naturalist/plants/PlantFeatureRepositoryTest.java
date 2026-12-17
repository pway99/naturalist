package com.naturalist.plants;

import com.naturalist.RandomValue;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Behavioral contract for {@link PlantRepository.FeatureRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002). Supplies
 * {@code PlantFeature}-specific identity constants and entity construction. Mirrors
 * {@code InsectFeatureEntityRepositoryTest}.
 */
interface PlantFeatureRepositoryTest
        extends EntityRepositoryTest<PlantFeatureId, PlantFeature> {

    @Override
    PlantRepository.FeatureRepository repository();

    @Override
    default TestEntitySource<PlantFeatureId, PlantFeature> source() {
        return db.getNamed(PlantFeatureTestEntitySource.class);
    }

    @Override
    default PlantFeatureId notFoundName() {
        return TestPlantsIdentifiers.PlantFeatures.NotFound.id;
    }

    @Override
    default List<PlantFeatureId> knownEntityNames() {
        return List.of(
                TestPlantsIdentifiers.PlantFeatures.RayFlorets,
                TestPlantsIdentifiers.PlantFeatures.OppositeLeaves);
    }

    @Override
    default PlantFeature newEntity() {
        return new PlantFeature(
                PlantFeatureId.create(),
                "new feature " + RandomValue.string());
    }

    @Override
    default PlantFeature ghostEntity() {
        return new PlantFeature(
                PlantFeatureId.create(),
                "ghost feature " + RandomValue.string());
    }

    @Override
    default PlantFeature modifiedEntity(PlantFeature original) {
        Observer.forClass(PlantFeatureRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new PlantFeature(
                original.id(),
                "modified-" + RandomValue.string());
    }

    /**
     * The value is a feature's identity, not the id its caller minted: saving a value the store already holds answers
     * that stored row and adds none, as a feature written for a second rank must, or the write fails on the unique
     * value and the rank's whole description rolls back.
     */
    @Test
    default void save_valueAlreadyStored_answersTheStoredRow() {
        PlantFeature stored = repository().getByName(knownEntityNames().getFirst()).orElseThrow();
        PlantFeature again = PlantFeature.of(PlantFeatureId.create(), stored.value());

        PlantFeature persisted = repository().save(again);

        assertEntityEquals(persisted, stored);
        assertThat(repository().getByName(again.id())).isEmpty();
    }
}
