package com.naturalist.insects;

import com.naturalist.RandomValue;
import java.util.stream.Collectors;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicSpecies;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link InsectRepository.SpeciesRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 * Supplies InsectSpeciesInfo-specific identity constants and entity construction.
 */
interface InsectSpeciesRepositoryTest
        extends EntityRepositoryTest<InsectSpeciesName, InsectSpeciesInfo> {

    @Override
    InsectRepository.SpeciesRepository repository();

    @Override
    default TestEntitySource<InsectSpeciesName, InsectSpeciesInfo> source() {
        return db.getNamed(InsectSpeciesTestEntitySource.class);
    }

    @Override
    default InsectSpeciesName notFoundName() {
        return TestInsectsIdentifiers.InsectSpecies.NotFound.name;
    }

    @Override
    default List<InsectSpeciesName> knownEntityNames() {
        return List.of(
                TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name,
                TestInsectsIdentifiers.InsectSpecies.ColiasEurytheme.name);
    }

    @Override
    default InsectSpeciesInfo newEntity() {
        return new InsectSpeciesInfo(
                InsectSpeciesName.of("empoasca-testxx"),
                InsectGenusName.of("empoasca"),
                TaxonomicSpecies.of("testxx"),
                description(),
                Set.of(),
                null,
                null,
                null, null, null, null,
                null, null, null, null);
    }

    @Override
    default InsectSpeciesInfo ghostEntity() {
        return new InsectSpeciesInfo(
                InsectSpeciesName.of("empoasca-ghostxx"),
                InsectGenusName.of("empoasca"),
                TaxonomicSpecies.of("ghostxx"),
                description(),
                Set.of(),
                null,
                null,
                null, null, null, null,
                null, null, null, null);
    }

    @Override
    default InsectSpeciesInfo modifiedEntity(InsectSpeciesInfo original) {
        Observer.forClass(InsectSpeciesRepositoryTest.class).arguments("modifiedEntity", i -> i
                .observable(original, "original"))
                .throwWhenInvalid();
        return new InsectSpeciesInfo(
                original.name(),
                // the genus and epithet spell the immutable name, so they stay (nameIsGenusAndEpithet)
                original.genusName(),
                original.epithet(),
                description(),
                Set.of(),
                RandomValue.string(),
                null,
                null,
                new InsectSpeciesInfo.Voltinism(
                        InsectSpeciesInfo.Voltinism.VoltinismPattern.UNIVOLTINE,
                        RandomValue.string()),
                null,
                null,
                new InsectSpeciesInfo.GardenConnections(
                        List.of(RandomValue.string()),
                        RandomValue.string(),
                        RandomValue.string()),
                new InsectSpeciesInfo.BeneficialProfile(
                        RandomValue.string(),
                        RandomValue.string(),
                        RandomValue.string()),
                null, null);
    }

    @Test
    default void getByEolPages_known() {
        // a fixture rank EOL does not hold has no page, so only the known ranks that have one are asked for
        List<InsectSpeciesInfo> paged = repository().getByEntityNameSet(Set.copyOf(knownEntityNames())).stream()
                .filter(r -> r.eolPage() != null).toList();
        Set<EolPageId> pages = paged.stream().map(InsectSpeciesInfo::eolPage).collect(Collectors.toSet());
        assertThat(pages).as("fixture pages for the known ranks").isNotEmpty();

        assertThat(repository().getByEolPages(pages))
                .extracting(InsectSpeciesInfo::name)
                .containsExactlyInAnyOrderElementsOf(paged.stream().map(InsectSpeciesInfo::name).toList());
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
        InsectGenusName halictus = TestInsectsIdentifiers.InsectGenus.Halictus.name;
        InsectSpeciesInfo seeded = newEntity();
        // the name spells the genus, so a species moved under Halictus is named for it (nameIsGenusAndEpithet)
        InsectSpeciesInfo underHalictus = new InsectSpeciesInfo(
                InsectSpeciesName.of(NamedValues.value(halictus) + "-" + NamedValues.value(seeded.epithet())),
                halictus,
                seeded.epithet(),
                seeded.description(),
                seeded.commonNames(),
                null, null, null, null,
                null, null, null, null, null, null);
        repository().insert(underHalictus);

        List<InsectSpeciesInfo> results = repository().getByGenusName(halictus);

        assertThat(results)
                .extracting(InsectSpeciesInfo::name)
                .extracting(InsectSpeciesName::value)
                .contains(NamedValues.value(underHalictus.name()));
    }

    @Test
    default void getByGenusName_returnsEmptyForUnknownGenus() {
        InsectGenusName unknown = TestInsectsIdentifiers.InsectGenus.NotFound.name;

        List<InsectSpeciesInfo> results = repository().getByGenusName(unknown);

        assertThat(results).isEmpty();
    }

    @Test
    default void getByGenusNames_rejectsNull() {
        assertThatThrownBy(() -> repository().getByGenusNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("genusNames");
    }

    @Test
    default void getByGenusNames_returnsSpeciesAcrossTheGivenGenera() {
        List<InsectSpeciesInfo> result = repository().getByGenusNames(Set.of(
                TestInsectsIdentifiers.InsectGenus.Drosophila.name,
                TestInsectsIdentifiers.InsectGenus.Battus.name));

        assertThat(result).extracting(InsectSpeciesInfo::name)
                .contains(
                        TestInsectsIdentifiers.InsectSpecies.DrosophilaFunebris.name,
                        TestInsectsIdentifiers.InsectSpecies.DrosophilaMelanogaster.name,
                        TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name)
                .doesNotContain(TestInsectsIdentifiers.InsectSpecies.ColiasEurytheme.name);
        assertThat(result).allSatisfy(species ->
                assertThat(species.genusName()).isIn(
                        TestInsectsIdentifiers.InsectGenus.Drosophila.name,
                        TestInsectsIdentifiers.InsectGenus.Battus.name));
    }

}
