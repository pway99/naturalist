package com.naturalist.insects;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;

import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Behavioral contract for {@link InsectRepository.FeatureRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002). Supplies
 * {@code InsectFeature}-specific identity constants and entity construction.
 */
interface InsectFeatureEntityRepositoryTest
        extends EntityRepositoryTest<InsectFeatureId, InsectFeature> {

    @Override
    InsectRepository.FeatureRepository repository();

    @Override
    default TestEntitySource<InsectFeatureId, InsectFeature> source() {
        return db.getNamed(InsectFeatureTestEntitySource.class);
    }

    @Override
    default InsectFeatureId notFoundName() {
        return TestInsectsIdentifiers.InsectFeature.NotFound.id;
    }

    @Override
    default List<InsectFeatureId> knownEntityNames() {
        return List.of(
                TestInsectsIdentifiers.InsectFeature.CompleteMetamorphosis.id,
                TestInsectsIdentifiers.InsectFeature.IncompleteMetamorphosis.id,
                TestInsectsIdentifiers.InsectFeature.ScaledWings.id);
    }

    @Override
    default InsectFeature newEntity() {
        return new InsectFeature(
                InsectFeatureId.create(),
                "net-veined wings");
    }

    @Override
    default InsectFeature ghostEntity() {
        return new InsectFeature(
                InsectFeatureId.create(),
                "bioluminescent abdomen");
    }

    @Override
    default InsectFeature modifiedEntity(InsectFeature original) {
        Observer.forClass(InsectFeatureEntityRepositoryTest.class).arguments("modifiedEntity", i -> i
                .observable(original, "original"))
                .throwWhenInvalid();
        return new InsectFeature(
                original.id(),
                "modified-" + original.value());
    }

    /**
     * The value is a feature's identity, not the id its caller minted: saving a value the store already holds answers
     * that stored row and adds none, as a feature written for a second rank must, or the write fails on the unique
     * value and the rank's whole description rolls back.
     */
    @Test
    default void save_valueAlreadyStored_answersTheStoredRow() {
        InsectFeature stored = repository().getByName(knownEntityNames().getFirst()).orElseThrow();
        InsectFeature again = InsectFeature.of(InsectFeatureId.create(), stored.value());

        InsectFeature persisted = repository().save(again);

        assertEntityEquals(persisted, stored);
        assertThat(repository().getByName(again.id())).isEmpty();
    }
}
