package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import java.util.stream.Collectors;
import com.naturalist.RandomValue;
import com.naturalist.clades.CladeName;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.taxonomy.TaxonomicOrder;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What every {@link VertebrateRepository.OrderRepository} does, in memory or on Postgres, besides the {@link EntityRepositoryTest} cases. */
interface VertebrateOrderRepositoryTest extends EntityRepositoryTest<VertebrateOrderName, VertebrateOrder> {

    @Override
    VertebrateRepository.OrderRepository repository();

    @Override
    default TestEntitySource<VertebrateOrderName, VertebrateOrder> source() {
        return db.getNamed(VertebrateOrderTestEntitySource.class);
    }

    @Override
    default VertebrateOrderName notFoundName() {
        return TestVertebratesIdentifiers.VertebrateOrders.NotFound.name;
    }

    @Override
    default List<VertebrateOrderName> knownEntityNames() {
        return List.of(TestVertebratesIdentifiers.VertebrateOrders.Passeriformes.name, TestVertebratesIdentifiers.VertebrateOrders.Squamata.name);
    }

    @Override
    default VertebrateOrder newEntity() {
        return new VertebrateOrder(
                VertebrateOrderName.of("test-new-xx"),
                VertebrateGroup.BIRD,
                TaxonomicOrder.of("Order" + RandomValue.string()),
                description(),
                Set.of(),
                null,
                null);
    }

    @Override
    default VertebrateOrder ghostEntity() {
        return new VertebrateOrder(
                VertebrateOrderName.of("test-ghost-xx"),
                VertebrateGroup.BIRD,
                TaxonomicOrder.of("Order" + RandomValue.string()),
                description(),
                Set.of(),
                null,
                null);
    }

    @Override
    default VertebrateOrder modifiedEntity(VertebrateOrder original) {
        observer.arguments("modifiedEntity", i -> i
                .namedEntity(original, "original"))
                .throwWhenInvalid();
        return new VertebrateOrder(
                original.name(),
                VertebrateGroup.REPTILE,
                TaxonomicOrder.of("Order" + RandomValue.string()),
                description(),
                Set.of(CommonName.of("alt-" + RandomValue.string())),
                CladeName.of("reptilia"),
                null);
    }

    @Test
    default void getByGroup_rejectsNull() {
        assertThatThrownBy(() -> repository().getByGroup(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("group");
    }

    @Test
    default void getByGroup_tellsTheBirdsFromTheReptiles() {
        assertThat(repository().getByGroup(VertebrateGroup.REPTILE))
                .extracting(order -> NamedValues.value(order.name()))
                .containsExactlyInAnyOrder("squamata", "testudines");
        assertThat(repository().getByGroup(VertebrateGroup.BIRD))
                .extracting(order -> NamedValues.value(order.name()))
                .contains("passeriformes", "piciformes")
                .doesNotContain("squamata", "testudines");
    }

    private static Description description() {
        return new Description(RandomValue.string(), RandomValue.string(), RandomValue.string(), RandomValue.string());
    }

    @Test
    default void getByEolPages_known() {
        // a fixture rank EOL does not hold has no page, so only the known ranks that have one are asked for
        List<VertebrateOrder> paged = repository().getByEntityNameSet(Set.copyOf(knownEntityNames())).stream()
                .filter(r -> r.eolPage() != null).toList();
        Set<EolPageId> pages = paged.stream().map(VertebrateOrder::eolPage).collect(Collectors.toSet());
        assertThat(pages).as("fixture pages for the known ranks").isNotEmpty();

        assertThat(repository().getByEolPages(pages))
                .extracting(VertebrateOrder::name)
                .containsExactlyInAnyOrderElementsOf(paged.stream().map(VertebrateOrder::name).toList());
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
}
