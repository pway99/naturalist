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
import com.naturalist.taxonomy.TaxonomicFamily;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What every {@link VertebrateRepository.FamilyRepository} does, in memory or on Postgres, besides the {@link EntityRepositoryTest} cases. */
interface VertebrateFamilyRepositoryTest extends EntityRepositoryTest<VertebrateFamilyName, VertebrateFamily> {

    @Override
    VertebrateRepository.FamilyRepository repository();

    @Override
    default TestEntitySource<VertebrateFamilyName, VertebrateFamily> source() {
        return db.getNamed(VertebrateFamilyTestEntitySource.class);
    }

    @Override
    default VertebrateFamilyName notFoundName() {
        return TestVertebratesIdentifiers.VertebrateFamilies.NotFound.name;
    }

    @Override
    default List<VertebrateFamilyName> knownEntityNames() {
        return List.of(TestVertebratesIdentifiers.VertebrateFamilies.Corvidae.name, TestVertebratesIdentifiers.VertebrateFamilies.Colubridae.name);
    }

    @Override
    default VertebrateFamily newEntity() {
        return new VertebrateFamily(
                VertebrateFamilyName.of("test-new-xx"),
                TestVertebratesIdentifiers.VertebrateOrders.Squamata.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                description(),
                Set.of(),
                null,
                null);
    }

    @Override
    default VertebrateFamily ghostEntity() {
        return new VertebrateFamily(
                VertebrateFamilyName.of("test-ghost-xx"),
                TestVertebratesIdentifiers.VertebrateOrders.Squamata.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                description(),
                Set.of(),
                null,
                null);
    }

    @Override
    default VertebrateFamily modifiedEntity(VertebrateFamily original) {
        observer.arguments("modifiedEntity", i -> i
                .namedEntity(original, "original"))
                .throwWhenInvalid();
        return new VertebrateFamily(
                original.name(),
                TestVertebratesIdentifiers.VertebrateOrders.Testudines.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                description(),
                Set.of(CommonName.of("alt-" + RandomValue.string())),
                CladeName.of("serpentes"),
                null);
    }

    @Test
    default void getByOrderName_rejectsNull() {
        assertThatThrownBy(() -> repository().getByOrderName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("orderName");
    }

    @Test
    default void getByOrderName_known() {
        assertThat(repository().getByOrderName(TestVertebratesIdentifiers.VertebrateOrders.Squamata.name))
                .extracting(rank -> NamedValues.value(rank.name()))
                .containsExactlyInAnyOrder("phrynosomatidae", "anguidae", "scincidae", "colubridae", "viperidae");
    }

    @Test
    default void getByOrderName_notFound() {
        assertThat(repository().getByOrderName(TestVertebratesIdentifiers.VertebrateOrders.NotFound.name)).isEmpty();
    }

    @Test
    default void getByOrderNames_rejectsNull() {
        assertThatThrownBy(() -> repository().getByOrderNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("orderNames");
    }

    @Test
    default void getByOrderNames_known_leavesOutTheUnknown() {
        List<VertebrateFamily> expected = source().entityStream()
                .filter(rank -> Set.of(TestVertebratesIdentifiers.VertebrateOrders.Squamata.name, TestVertebratesIdentifiers.VertebrateOrders.Testudines.name)
                        .contains(rank.orderName()))
                .toList();

        List<VertebrateFamily> result = repository().getByOrderNames(Set.of(
                TestVertebratesIdentifiers.VertebrateOrders.Squamata.name,
                TestVertebratesIdentifiers.VertebrateOrders.Testudines.name,
                TestVertebratesIdentifiers.VertebrateOrders.NotFound.name));

        assertThat(result).extracting(VertebrateFamily::orderName)
                .contains(TestVertebratesIdentifiers.VertebrateOrders.Squamata.name, TestVertebratesIdentifiers.VertebrateOrders.Testudines.name);
        assertEntityListEqualsInAnyOrder(result, expected);
    }

    @Test
    default void getByOrderNames_notFound() {
        assertThat(repository().getByOrderNames(Set.of(TestVertebratesIdentifiers.VertebrateOrders.NotFound.name))).isEmpty();
    }

    private static Description description() {
        return new Description(RandomValue.string(), RandomValue.string(), RandomValue.string(), RandomValue.string());
    }

    @Test
    default void getByEolPages_known() {
        // a fixture rank EOL does not hold has no page, so only the known ranks that have one are asked for
        List<VertebrateFamily> paged = repository().getByEntityNameSet(Set.copyOf(knownEntityNames())).stream()
                .filter(r -> r.eolPage() != null).toList();
        Set<EolPageId> pages = paged.stream().map(VertebrateFamily::eolPage).collect(Collectors.toSet());
        assertThat(pages).as("fixture pages for the known ranks").isNotEmpty();

        assertThat(repository().getByEolPages(pages))
                .extracting(VertebrateFamily::name)
                .containsExactlyInAnyOrderElementsOf(paged.stream().map(VertebrateFamily::name).toList());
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
