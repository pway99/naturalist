package com.naturalist.arachnids;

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
                null, null);
    }

    @Override
    default ArachnidOrder ghostEntity() {
        return new ArachnidOrder(
                ArachnidOrderName.of("test-ghost-order-xx"),
                TaxonomicOrder.of("Order" + RandomValue.string()),
                description(),
                Set.of(),
                null, null);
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
                null, null);
    }

    @Test
    default void getByEolPages_known() {
        // a fixture rank EOL does not hold has no page, so only the known ranks that have one are asked for
        List<ArachnidOrder> paged = repository().getByEntityNameSet(Set.copyOf(knownEntityNames())).stream()
                .filter(r -> r.eolPage() != null).toList();
        Set<EolPageId> pages = paged.stream().map(ArachnidOrder::eolPage).collect(Collectors.toSet());
        assertThat(pages).as("fixture pages for the known ranks").isNotEmpty();

        assertThat(repository().getByEolPages(pages))
                .extracting(ArachnidOrder::name)
                .containsExactlyInAnyOrderElementsOf(paged.stream().map(ArachnidOrder::name).toList());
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
