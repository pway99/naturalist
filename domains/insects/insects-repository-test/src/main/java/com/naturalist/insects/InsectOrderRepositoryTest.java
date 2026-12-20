package com.naturalist.insects;

import com.naturalist.RandomValue;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicOrder;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Behavioral contract for {@link InsectRepository.OrderRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 * Supplies InsectOrderInfo-specific identity constants and entity construction.
 */
interface InsectOrderRepositoryTest
        extends EntityRepositoryTest<InsectOrderName, InsectOrderInfo> {

    @Override
    InsectRepository.OrderRepository repository();

    @Override
    default TestEntitySource<InsectOrderName, InsectOrderInfo> source() {
        return db.getNamed(InsectOrderTestEntitySource.class);
    }

    @Override
    default InsectOrderName notFoundName() {
        return TestInsectsIdentifiers.InsectOrder.NotFound.name;
    }

    @Override
    default List<InsectOrderName> knownEntityNames() {
        return List.of(
                TestInsectsIdentifiers.InsectOrder.Diptera.name,
                TestInsectsIdentifiers.InsectOrder.Hymenoptera.name);
    }

    @Override
    default InsectOrderInfo newEntity() {
        return new InsectOrderInfo(
                InsectOrderName.of("test-order-xx"),
                TaxonomicOrder.of("Test-order-xx"),
                description(),
                Set.of(),
                null, null);
    }

    @Override
    default InsectOrderInfo ghostEntity() {
        return new InsectOrderInfo(
                InsectOrderName.of("test-ghost-order-xx"),
                TaxonomicOrder.of("Test-ghost-order-xx"),
                description(),
                Set.of(),
                null, null);
    }

    @Override
    default InsectOrderInfo modifiedEntity(InsectOrderInfo original) {
        Observer.forClass(InsectOrderRepositoryTest.class).arguments("modifiedEntity", i -> i
                .observable(original, "original"))
                .throwWhenInvalid();
        return new InsectOrderInfo(
                original.name(),
                // a different spelling with the same slug, since the name is immutable (nameIsSlugOfOrder)
                TaxonomicOrder.of(NamedValues.value(original.name()).toUpperCase(Locale.ROOT)),
                description(),
                Set.of(CommonName.of("alt-" + RandomValue.string())),
                null, null);
    }

    @Test
    default void getByEolPages_known() {
        // a fixture rank EOL does not hold has no page, so only the known ranks that have one are asked for
        List<InsectOrderInfo> paged = repository().getByEntityNameSet(Set.copyOf(knownEntityNames())).stream()
                .filter(r -> r.eolPage() != null).toList();
        Set<EolPageId> pages = paged.stream().map(InsectOrderInfo::eolPage).collect(Collectors.toSet());
        assertThat(pages).as("fixture pages for the known ranks").isNotEmpty();

        assertThat(repository().getByEolPages(pages))
                .extracting(InsectOrderInfo::name)
                .containsExactlyInAnyOrderElementsOf(paged.stream().map(InsectOrderInfo::name).toList());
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
