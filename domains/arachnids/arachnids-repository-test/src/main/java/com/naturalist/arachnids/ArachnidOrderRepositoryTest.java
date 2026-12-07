package com.naturalist.arachnids;

import com.naturalist.RandomValue;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicOrder;

import java.util.List;
import java.util.Set;

/**
 * Behavioral contract for {@link ArachnidRepository.OrderRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 * Supplies ArachnidOrder-specific identity constants and entity construction.
 */
interface ArachnidOrderRepositoryTest
        extends EntityRepositoryTest<ArachnidOrderName, ArachnidOrder> {

    @Override
    ArachnidRepository.OrderRepository repository();


    @Override
    default TestEntitySource<ArachnidOrderName, ArachnidOrder> source() {
        return db.getNamed(ArachnidOrderTestEntitySource.class);
    }

    @Override
    default ArachnidOrderName notFoundName() {
        return TestArachnidsIdentifiers.ArachnidOrders.NotFound.name;
    }

    @Override
    default List<ArachnidOrderName> knownEntityNames() {
        return List.of(
                TestArachnidsIdentifiers.ArachnidOrders.Araneae.name,
                TestArachnidsIdentifiers.ArachnidOrders.Opiliones.name);
    }

    @Override
    default ArachnidOrder newEntity() {
        return new ArachnidOrder(
                ArachnidOrderName.of("test-order-xx"),
                TaxonomicOrder.of("Order" + RandomValue.string()),
                description(),
                Set.of(),
                null);
    }

    @Override
    default ArachnidOrder ghostEntity() {
        return new ArachnidOrder(
                ArachnidOrderName.of("test-ghost-order-xx"),
                TaxonomicOrder.of("Order" + RandomValue.string()),
                description(),
                Set.of(),
                null);
    }

    @Override
    default ArachnidOrder modifiedEntity(ArachnidOrder original) {
        Observer.forClass(ArachnidOrderRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new ArachnidOrder(
                original.name(),
                TaxonomicOrder.of("Order" + RandomValue.string()),
                description(),
                Set.of(CommonName.of("alt-" + RandomValue.string())),
                null);
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
