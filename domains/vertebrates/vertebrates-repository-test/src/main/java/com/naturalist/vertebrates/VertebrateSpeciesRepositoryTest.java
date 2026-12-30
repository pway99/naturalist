package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import java.util.stream.Collectors;
import com.naturalist.RandomValue;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What every {@link VertebrateRepository.SpeciesRepository} does, in memory or on Postgres, besides the {@link EntityRepositoryTest} cases. */
interface VertebrateSpeciesRepositoryTest extends EntityRepositoryTest<VertebrateSpeciesName, VertebrateSpecies> {

    @Override
    VertebrateRepository.SpeciesRepository repository();

    @Override
    default TestEntitySource<VertebrateSpeciesName, VertebrateSpecies> source() {
        return db.getNamed(VertebrateSpeciesTestEntitySource.class);
    }

    @Override
    default VertebrateSpeciesName notFoundName() {
        return TestVertebratesIdentifiers.Species.NotFound.name;
    }

    @Override
    default List<VertebrateSpeciesName> knownEntityNames() {
        return List.of(TestVertebratesIdentifiers.Species.MelanerpesFormicivorus.name, TestVertebratesIdentifiers.Species.CrotalusOreganus.name);
    }

    @Override
    default VertebrateSpecies newEntity() {
        return new VertebrateSpecies(
                VertebrateSpeciesName.of("test-new-xx"),
                TestVertebratesIdentifiers.VertebrateGenera.Melanerpes.name,
                TaxonomicSpecies.of("species" + RandomValue.string()),
                description(),
                Set.of(),
                null);
    }

    @Override
    default VertebrateSpecies ghostEntity() {
        return new VertebrateSpecies(
                VertebrateSpeciesName.of("test-ghost-xx"),
                TestVertebratesIdentifiers.VertebrateGenera.Melanerpes.name,
                TaxonomicSpecies.of("species" + RandomValue.string()),
                description(),
                Set.of(),
                null);
    }

    @Override
    default VertebrateSpecies modifiedEntity(VertebrateSpecies original) {
        observer.arguments("modifiedEntity", i -> i
                .namedEntity(original, "original"))
                .throwWhenInvalid();
        return new VertebrateSpecies(
                original.name(),
                TestVertebratesIdentifiers.VertebrateGenera.Crotalus.name,
                TaxonomicSpecies.of("species" + RandomValue.string()),
                description(),
                Set.of(CommonName.of("alt-" + RandomValue.string())),
                null);
    }

    @Test
    default void getByGenusName_rejectsNull() {
        assertThatThrownBy(() -> repository().getByGenusName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("genusName");
    }

    @Test
    default void getByGenusName_known() {
        assertThat(repository().getByGenusName(TestVertebratesIdentifiers.VertebrateGenera.Melanerpes.name))
                .extracting(rank -> NamedValues.value(rank.name()))
                .containsExactlyInAnyOrder("melanerpes-formicivorus");
    }

    @Test
    default void getByGenusName_notFound() {
        assertThat(repository().getByGenusName(TestVertebratesIdentifiers.VertebrateGenera.NotFound.name)).isEmpty();
    }

    @Test
    default void getByGenusNames_rejectsNull() {
        assertThatThrownBy(() -> repository().getByGenusNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("genusNames");
    }

    @Test
    default void getByGenusNames_known_leavesOutTheUnknown() {
        List<VertebrateSpecies> expected = source().entityStream()
                .filter(rank -> Set.of(TestVertebratesIdentifiers.VertebrateGenera.Melanerpes.name, TestVertebratesIdentifiers.VertebrateGenera.Crotalus.name)
                        .contains(rank.genusName()))
                .toList();

        List<VertebrateSpecies> result = repository().getByGenusNames(Set.of(
                TestVertebratesIdentifiers.VertebrateGenera.Melanerpes.name,
                TestVertebratesIdentifiers.VertebrateGenera.Crotalus.name,
                TestVertebratesIdentifiers.VertebrateGenera.NotFound.name));

        assertThat(result).extracting(VertebrateSpecies::genusName)
                .contains(TestVertebratesIdentifiers.VertebrateGenera.Melanerpes.name, TestVertebratesIdentifiers.VertebrateGenera.Crotalus.name);
        assertEntityListEqualsInAnyOrder(result, expected);
    }

    @Test
    default void getByGenusNames_notFound() {
        assertThat(repository().getByGenusNames(Set.of(TestVertebratesIdentifiers.VertebrateGenera.NotFound.name))).isEmpty();
    }

    private static Description description() {
        return new Description(RandomValue.string(), RandomValue.string(), RandomValue.string(), RandomValue.string());
    }

    @Test
    default void getByEolPages_known() {
        // a fixture rank EOL does not hold has no page, so only the known ranks that have one are asked for
        List<VertebrateSpecies> paged = repository().getByEntityNameSet(Set.copyOf(knownEntityNames())).stream()
                .filter(r -> r.eolPage() != null).toList();
        Set<EolPageId> pages = paged.stream().map(VertebrateSpecies::eolPage).collect(Collectors.toSet());
        assertThat(pages).as("fixture pages for the known ranks").isNotEmpty();

        assertThat(repository().getByEolPages(pages))
                .extracting(VertebrateSpecies::name)
                .containsExactlyInAnyOrderElementsOf(paged.stream().map(VertebrateSpecies::name).toList());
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
