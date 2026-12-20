package com.naturalist.arachnids;

import com.naturalist.RandomValue;
import java.util.stream.Collectors;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicFamily;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link ArachnidRepository.FamilyRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 * Supplies ArachnidFamily-specific identity constants and entity construction.
 */
interface ArachnidFamilyRepositoryTest
        extends EntityRepositoryTest<ArachnidFamilyName, ArachnidFamily> {

    @Override
    ArachnidRepository.FamilyRepository repository();

    @Override
    default TestEntitySource<ArachnidFamilyName, ArachnidFamily> source() {
        return db.getNamed(ArachnidFamilyTestEntitySource.class);
    }

    @Override
    default ArachnidFamilyName notFoundName() {
        return TestArachnidsIdentifiers.ArachnidFamilies.NotFound.name;
    }

    @Override
    default List<ArachnidFamilyName> knownEntityNames() {
        return List.of(
                TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name,
                TestArachnidsIdentifiers.ArachnidFamilies.Lycosidae.name);
    }

    @Override
    default ArachnidFamily newEntity() {
        return new ArachnidFamily(
                ArachnidFamilyName.of("test-family-xx"),
                TestArachnidsIdentifiers.ArachnidOrders.Araneae.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                description(),
                Set.of(),
                HuntingStrategy.AMBUSH,
                null, null);
    }

    @Override
    default ArachnidFamily ghostEntity() {
        return new ArachnidFamily(
                ArachnidFamilyName.of("test-ghost-xx"),
                TestArachnidsIdentifiers.ArachnidOrders.Araneae.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                description(),
                Set.of(),
                HuntingStrategy.AMBUSH,
                null, null);
    }

    @Override
    default ArachnidFamily modifiedEntity(ArachnidFamily original) {
        Observer.forClass(ArachnidFamilyRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new ArachnidFamily(
                original.name(),
                TestArachnidsIdentifiers.ArachnidOrders.Araneae.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                description(),
                Set.of(CommonName.of("alt-" + RandomValue.string())),
                HuntingStrategy.ACTIVE_PURSUIT,
                "changed", null);
    }

    @Test
    default void getByEolPages_known() {
        // a fixture rank EOL does not hold has no page, so only the known ranks that have one are asked for
        List<ArachnidFamily> paged = repository().getByEntityNameSet(Set.copyOf(knownEntityNames())).stream()
                .filter(r -> r.eolPage() != null).toList();
        Set<EolPageId> pages = paged.stream().map(ArachnidFamily::eolPage).collect(Collectors.toSet());
        assertThat(pages).as("fixture pages for the known ranks").isNotEmpty();

        assertThat(repository().getByEolPages(pages))
                .extracting(ArachnidFamily::name)
                .containsExactlyInAnyOrderElementsOf(paged.stream().map(ArachnidFamily::name).toList());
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

    @Test
    default void getByOrderName_rejectsNull() {
        assertThatThrownBy(() -> repository().getByOrderName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("orderName");
    }

    @Test
    default void getByOrderName_returnsFamiliesWithMatchingOrderName() {
        // Araneae carries four catalogued families — enough to distinguish a real
        // order join from a single-entity lookup.
        List<ArachnidFamily> results = repository().getByOrderName(
                TestArachnidsIdentifiers.ArachnidOrders.Araneae.name);

        assertThat(results)
                .extracting(ArachnidFamily::name)
                .extracting(ArachnidFamilyName::value)
                .containsExactlyInAnyOrder("thomisidae", "lycosidae", "araneidae", "salticidae");
    }

    @Test
    default void getByOrderName_returnsEmptyForUnknownOrder() {
        List<ArachnidFamily> results = repository().getByOrderName(
                TestArachnidsIdentifiers.ArachnidOrders.NotFound.name);

        assertThat(results).isEmpty();
    }

    @Test
    default void getByOrderNames_rejectsNull() {
        assertThatThrownBy(() -> repository().getByOrderNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("orderNames");
    }

    @Test
    default void getByOrderNames_partialMatch_returnsOnlyKnownOrders() {
        List<ArachnidFamily> results = repository().getByOrderNames(Set.of(
                TestArachnidsIdentifiers.ArachnidOrders.Araneae.name,
                TestArachnidsIdentifiers.ArachnidOrders.NotFound.name));

        assertThat(results)
                .extracting(ArachnidFamily::name)
                .contains(TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name,
                        TestArachnidsIdentifiers.ArachnidFamilies.Salticidae.name);
        assertThat(results).allSatisfy(family -> assertThat(family.orderName())
                .isEqualTo(TestArachnidsIdentifiers.ArachnidOrders.Araneae.name));
    }
}
