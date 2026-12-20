package com.naturalist.plants;

import com.naturalist.RandomValue;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicOrder;

import java.util.List;
import java.util.Set;

/**
 * Behavioral contract for {@link PlantRepository.OrderRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 * Supplies PlantOrder-specific identity constants and entity construction.
 */
interface PlantOrderRepositoryTest
        extends EntityRepositoryTest<PlantOrderName, PlantOrder> {

    @Override
    PlantRepository.OrderRepository repository();

    @Override
    default TestEntitySource<PlantOrderName, PlantOrder> source() {
        return db.getNamed(PlantOrderTestEntitySource.class);
    }

    @Override
    default PlantOrderName notFoundName() {
        return TestPlantsIdentifiers.PlantOrders.NotFound.name;
    }

    @Override
    default List<PlantOrderName> knownEntityNames() {
        return List.of(
                TestPlantsIdentifiers.PlantOrders.Lamiales.name,
                TestPlantsIdentifiers.PlantOrders.Piperales.name);
    }

    @Override
    default PlantOrder newEntity() {
        return new PlantOrder(
                PlantOrderName.of("test-order-xx"),
                TaxonomicOrder.of("Order" + RandomValue.string()),
                description(),
                Set.of(),
                null, null);
    }

    @Override
    default PlantOrder ghostEntity() {
        return new PlantOrder(
                PlantOrderName.of("test-ghost-order-xx"),
                TaxonomicOrder.of("Order" + RandomValue.string()),
                description(),
                Set.of(),
                null, null);
    }

    @Override
    default PlantOrder modifiedEntity(PlantOrder original) {
        Observer.forClass(PlantOrderRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new PlantOrder(
                original.name(),
                TaxonomicOrder.of("Order" + RandomValue.string()),
                description(),
                Set.of(CommonName.of("alt-" + RandomValue.string())),
                null, null);
    }

    @Test
    default void getByEolPages_known() {
        // a fixture rank EOL does not hold has no page, so only the known ranks that have one are asked for
        List<PlantOrder> paged = repository().getByEntityNameSet(Set.copyOf(knownEntityNames())).stream()
                .filter(r -> r.eolPage() != null).toList();
        Set<EolPageId> pages = paged.stream().map(PlantOrder::eolPage).collect(Collectors.toSet());
        assertThat(pages).as("fixture pages for the known ranks").isNotEmpty();

        assertThat(repository().getByEolPages(pages))
                .extracting(PlantOrder::name)
                .containsExactlyInAnyOrderElementsOf(paged.stream().map(PlantOrder::name).toList());
    }

    @Test
    default void getByEolPages_notFound() {
        assertThat(repository().getByEolPages(Set.of(EolPageId.of("999999999999")))).isEmpty();
    }

    @Test
    default void getByEolPages_null() {
        assertThatThrownBy(() -> repository().getByEolPages(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pages");
    }

    @Test
    default void getByEolPages_invalidPage() {
        assertThatThrownBy(() -> repository().getByEolPages(Set.of(EolPageId.of("not-a-page"))))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pages");
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
