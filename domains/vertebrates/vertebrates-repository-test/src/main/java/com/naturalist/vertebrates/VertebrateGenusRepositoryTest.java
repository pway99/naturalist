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
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What every {@link VertebrateRepository.GenusRepository} does, in memory or on Postgres, besides the {@link EntityRepositoryTest} cases. */
interface VertebrateGenusRepositoryTest extends EntityRepositoryTest<VertebrateGenusName, VertebrateGenus> {

    @Override
    VertebrateRepository.GenusRepository repository();

    @Override
    default TestEntitySource<VertebrateGenusName, VertebrateGenus> source() {
        return db.getNamed(VertebrateGenusTestEntitySource.class);
    }

    @Override
    default VertebrateGenusName notFoundName() {
        return TestVertebratesIdentifiers.VertebrateGenera.NotFound.name;
    }

    @Override
    default List<VertebrateGenusName> knownEntityNames() {
        return List.of(TestVertebratesIdentifiers.VertebrateGenera.Melanerpes.name, TestVertebratesIdentifiers.VertebrateGenera.Crotalus.name);
    }

    @Override
    default VertebrateGenus newEntity() {
        return new VertebrateGenus(
                VertebrateGenusName.of("test-new-xx"),
                TestVertebratesIdentifiers.VertebrateFamilies.Colubridae.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                TaxonomicGenus.of("Genus" + RandomValue.string()),
                description(),
                Set.of(),
                null);
    }

    @Override
    default VertebrateGenus ghostEntity() {
        return new VertebrateGenus(
                VertebrateGenusName.of("test-ghost-xx"),
                TestVertebratesIdentifiers.VertebrateFamilies.Colubridae.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                TaxonomicGenus.of("Genus" + RandomValue.string()),
                description(),
                Set.of(),
                null);
    }

    @Override
    default VertebrateGenus modifiedEntity(VertebrateGenus original) {
        observer.arguments("modifiedEntity", i -> i
                .namedEntity(original, "original"))
                .throwWhenInvalid();
        return new VertebrateGenus(
                original.name(),
                TestVertebratesIdentifiers.VertebrateFamilies.Viperidae.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                TaxonomicGenus.of("Genus" + RandomValue.string()),
                description(),
                Set.of(CommonName.of("alt-" + RandomValue.string())),
                null);
    }

    @Test
    default void getByFamilyName_rejectsNull() {
        assertThatThrownBy(() -> repository().getByFamilyName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("familyName");
    }

    @Test
    default void getByFamilyName_known() {
        assertThat(repository().getByFamilyName(TestVertebratesIdentifiers.VertebrateFamilies.Colubridae.name))
                .extracting(rank -> NamedValues.value(rank.name()))
                .containsExactlyInAnyOrder("pituophis", "contia", "lampropeltis", "thamnophis");
    }

    @Test
    default void getByFamilyName_notFound() {
        assertThat(repository().getByFamilyName(TestVertebratesIdentifiers.VertebrateFamilies.NotFound.name)).isEmpty();
    }

    @Test
    default void getByFamilyNames_rejectsNull() {
        assertThatThrownBy(() -> repository().getByFamilyNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("familyNames");
    }

    @Test
    default void getByFamilyNames_known_leavesOutTheUnknown() {
        List<VertebrateGenus> expected = source().entityStream()
                .filter(rank -> Set.of(TestVertebratesIdentifiers.VertebrateFamilies.Colubridae.name, TestVertebratesIdentifiers.VertebrateFamilies.Viperidae.name)
                        .contains(rank.familyName()))
                .toList();

        List<VertebrateGenus> result = repository().getByFamilyNames(Set.of(
                TestVertebratesIdentifiers.VertebrateFamilies.Colubridae.name,
                TestVertebratesIdentifiers.VertebrateFamilies.Viperidae.name,
                TestVertebratesIdentifiers.VertebrateFamilies.NotFound.name));

        assertThat(result).extracting(VertebrateGenus::familyName)
                .contains(TestVertebratesIdentifiers.VertebrateFamilies.Colubridae.name, TestVertebratesIdentifiers.VertebrateFamilies.Viperidae.name);
        assertEntityListEqualsInAnyOrder(result, expected);
    }

    @Test
    default void getByFamilyNames_notFound() {
        assertThat(repository().getByFamilyNames(Set.of(TestVertebratesIdentifiers.VertebrateFamilies.NotFound.name))).isEmpty();
    }

    private static Description description() {
        return new Description(RandomValue.string(), RandomValue.string(), RandomValue.string(), RandomValue.string());
    }

    @Test
    default void getByEolPages_known() {
        // a fixture rank EOL does not hold has no page, so only the known ranks that have one are asked for
        List<VertebrateGenus> paged = repository().getByEntityNameSet(Set.copyOf(knownEntityNames())).stream()
                .filter(r -> r.eolPage() != null).toList();
        Set<EolPageId> pages = paged.stream().map(VertebrateGenus::eolPage).collect(Collectors.toSet());
        assertThat(pages).as("fixture pages for the known ranks").isNotEmpty();

        assertThat(repository().getByEolPages(pages))
                .extracting(VertebrateGenus::name)
                .containsExactlyInAnyOrderElementsOf(paged.stream().map(VertebrateGenus::name).toList());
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
