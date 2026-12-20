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
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link ArachnidRepository.SpeciesRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 * Supplies ArachnidSpecies-specific identity constants and entity construction.
 */
interface ArachnidSpeciesRepositoryTest
        extends EntityRepositoryTest<ArachnidSpeciesName, ArachnidSpecies> {

    @Override
    ArachnidRepository.SpeciesRepository repository();


    @Override
    default TestEntitySource<ArachnidSpeciesName, ArachnidSpecies> source() {
        return db.getNamed(ArachnidSpeciesTestEntitySource.class);
    }

    @Override
    default ArachnidSpeciesName notFoundName() {
        return TestArachnidsIdentifiers.Species.NotFound.name;
    }

    @Override
    default List<ArachnidSpeciesName> knownEntityNames() {
        return List.of(
                TestArachnidsIdentifiers.Species.MisumessusOblongus.name,
                TestArachnidsIdentifiers.Species.ArgiopeAurantia.name);
    }

    @Override
    default ArachnidSpecies newEntity() {
        return new ArachnidSpecies(
                ArachnidSpeciesName.of("test-species-xx"),
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
                TaxonomicSpecies.of("species" + RandomValue.string()),
                description(),
                Set.of(),
                null,
                null, null);
    }

    @Override
    default ArachnidSpecies ghostEntity() {
        return new ArachnidSpecies(
                ArachnidSpeciesName.of("test-ghost-xx"),
                ArachnidGenusName.of("test-ghost-genus-xx"),
                TaxonomicSpecies.of("species" + RandomValue.string()),
                description(),
                Set.of(),
                null,
                null, null);
    }

    @Override
    default ArachnidSpecies modifiedEntity(ArachnidSpecies original) {
        Observer.forClass(ArachnidSpeciesRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new ArachnidSpecies(
                original.name(),
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
                TaxonomicSpecies.of("species" + RandomValue.string()),
                description(),
                Set.of(CommonName.of("alt-" + RandomValue.string())),
                HuntingStrategy.ACTIVE_PURSUIT,
                "changed", null);
    }

    @Test
    default void getByEolPages_known() {
        // a fixture rank EOL does not hold has no page, so only the known ranks that have one are asked for
        List<ArachnidSpecies> paged = repository().getByEntityNameSet(Set.copyOf(knownEntityNames())).stream()
                .filter(r -> r.eolPage() != null).toList();
        Set<EolPageId> pages = paged.stream().map(ArachnidSpecies::eolPage).collect(Collectors.toSet());
        assertThat(pages).as("fixture pages for the known ranks").isNotEmpty();

        assertThat(repository().getByEolPages(pages))
                .extracting(ArachnidSpecies::name)
                .containsExactlyInAnyOrderElementsOf(paged.stream().map(ArachnidSpecies::name).toList());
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
    default void getByGenusName_rejectsNull() {
        assertThatThrownBy(() -> repository().getByGenusName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("genusName");
    }

    @Test
    default void getByGenusName_returnsSpeciesWithMatchingGenusName() {
        List<ArachnidSpecies> results = repository().getByGenusName(
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name);

        assertThat(results)
                .extracting(ArachnidSpecies::name)
                .contains(TestArachnidsIdentifiers.Species.MisumessusOblongus.name);
        assertThat(results).allSatisfy(species -> assertThat(species.genusName())
                .isEqualTo(TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name));
    }

    @Test
    default void getByGenusName_returnsEmptyForUnknownGenus() {
        List<ArachnidSpecies> results = repository().getByGenusName(
                TestArachnidsIdentifiers.ArachnidGenera.NotFound.name);

        assertThat(results).isEmpty();
    }

    @Test
    default void getByGenusNames_rejectsNull() {
        assertThatThrownBy(() -> repository().getByGenusNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("genusNames");
    }

    @Test
    default void getByGenusNames_partialMatch_returnsOnlyKnownGenera() {
        List<ArachnidSpecies> results = repository().getByGenusNames(Set.of(
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
                TestArachnidsIdentifiers.ArachnidGenera.NotFound.name));

        assertThat(results)
                .extracting(ArachnidSpecies::name)
                .contains(TestArachnidsIdentifiers.Species.MisumessusOblongus.name);
        assertThat(results).allSatisfy(species -> assertThat(species.genusName())
                .isEqualTo(TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name));
    }
}
