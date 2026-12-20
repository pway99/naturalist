package com.naturalist.plants;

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
 * Behavioral contract for {@link PlantRepository.FamilyRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 * Supplies PlantFamily-specific identity constants and entity construction.
 */
interface PlantFamilyRepositoryTest
        extends EntityRepositoryTest<PlantFamilyName, PlantFamily> {

    @Override
    PlantRepository.FamilyRepository repository();

    @Override
    default TestEntitySource<PlantFamilyName, PlantFamily> source() {
        return db.getNamed(PlantFamilyTestEntitySource.class);
    }

    @Override
    default PlantFamilyName notFoundName() {
        return TestPlantsIdentifiers.PlantFamilies.NotFound.name;
    }

    @Override
    default List<PlantFamilyName> knownEntityNames() {
        return List.of(
                TestPlantsIdentifiers.PlantFamilies.Aristolochiaceae.name,
                TestPlantsIdentifiers.PlantFamilies.Lamiaceae.name);
    }

    @Override
    default PlantFamily newEntity() {
        return new PlantFamily(
                PlantFamilyName.of("test-family-xx"),
                TestPlantsIdentifiers.PlantOrders.Lamiales.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                description(),
                Set.of(), null);
    }

    @Override
    default PlantFamily ghostEntity() {
        return new PlantFamily(
                PlantFamilyName.of("test-ghost-xx"),
                TestPlantsIdentifiers.PlantOrders.Lamiales.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                description(),
                Set.of(), null);
    }

    @Override
    default PlantFamily modifiedEntity(PlantFamily original) {
        Observer.forClass(PlantFamilyRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new PlantFamily(
                original.name(),
                TestPlantsIdentifiers.PlantOrders.Piperales.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                description(),
                Set.of(CommonName.of("alt-" + RandomValue.string())), null);
    }

    @Test
    default void getByEolPages_known() {
        // a fixture rank EOL does not hold has no page, so only the known ranks that have one are asked for
        List<PlantFamily> paged = repository().getByEntityNameSet(Set.copyOf(knownEntityNames())).stream()
                .filter(r -> r.eolPage() != null).toList();
        Set<EolPageId> pages = paged.stream().map(PlantFamily::eolPage).collect(Collectors.toSet());
        assertThat(pages).as("fixture pages for the known ranks").isNotEmpty();

        assertThat(repository().getByEolPages(pages))
                .extracting(PlantFamily::name)
                .containsExactlyInAnyOrderElementsOf(paged.stream().map(PlantFamily::name).toList());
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
        // Malpighiales carries two catalogued families — enough to distinguish a real
        // order join from a single-entity lookup.
        List<PlantFamily> results = repository().getByOrderName(
                TestPlantsIdentifiers.PlantOrders.Malpighiales.name);

        assertThat(results)
                .extracting(PlantFamily::name)
                .extracting(PlantFamilyName::value)
                .contains("passifloraceae", "violaceae");
    }

    @Test
    default void getByOrderName_returnsEmptyForUnknownOrder() {
        List<PlantFamily> results = repository().getByOrderName(
                TestPlantsIdentifiers.PlantOrders.NotFound.name);

        assertThat(results).isEmpty();
    }
}
