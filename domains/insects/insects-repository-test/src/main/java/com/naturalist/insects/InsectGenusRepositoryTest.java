package com.naturalist.insects;

import com.naturalist.RandomValue;
import java.util.stream.Collectors;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicGenus;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link InsectRepository.GenusRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 * Supplies InsectGenusInfo-specific identity constants and entity construction.
 */
interface InsectGenusRepositoryTest
        extends EntityRepositoryTest<InsectGenusName, InsectGenusInfo> {

    @Override
    InsectRepository.GenusRepository repository();

    @Override
    default TestEntitySource<InsectGenusName, InsectGenusInfo> source() {
        return db.getNamed(InsectGenusTestEntitySource.class);
    }

    @Override
    default InsectGenusName notFoundName() {
        return TestInsectsIdentifiers.InsectGenus.NotFound.name;
    }

    @Override
    default List<InsectGenusName> knownEntityNames() {
        return List.of(
                TestInsectsIdentifiers.InsectGenus.Halictus.name,
                TestInsectsIdentifiers.InsectGenus.Andrena.name);
    }

    @Override
    default InsectGenusInfo newEntity() {
        return new InsectGenusInfo(
                InsectGenusName.of("test-genus-xx"),
                InsectFamilyName.of("tachinidae"),
                TaxonomicGenus.of("Test-genus-xx"),
                description(),
                Set.of(),
                null, null);
    }

    @Override
    default InsectGenusInfo ghostEntity() {
        // FK check is skipped because EntityNotFoundException fires first on
        // update; familyName slug here does not need to resolve.
        return new InsectGenusInfo(
                InsectGenusName.of("test-ghost-xx"),
                InsectFamilyName.of("test-ghost-family-xx"),
                TaxonomicGenus.of("Test-ghost-xx"),
                description(),
                Set.of(),
                null, null);
    }

    @Override
    default InsectGenusInfo modifiedEntity(InsectGenusInfo original) {
        Observer.forClass(InsectGenusRepositoryTest.class).arguments("modifiedEntity", i -> i
                .observable(original, "original"))
                .throwWhenInvalid();
        return new InsectGenusInfo(
                original.name(),
                InsectFamilyName.of("braconidae"),
                // a different spelling with the same slug, since the name is immutable (nameIsSlugOfGenus)
                TaxonomicGenus.of(NamedValues.value(original.name()).toUpperCase(Locale.ROOT)),
                description(),
                Set.of(CommonName.of("alt-" + RandomValue.string())),
                null, null);
    }

    @Test
    default void getByEolPages_known() {
        // a fixture rank EOL does not hold has no page, so only the known ranks that have one are asked for
        List<InsectGenusInfo> paged = repository().getByEntityNameSet(Set.copyOf(knownEntityNames())).stream()
                .filter(r -> r.eolPage() != null).toList();
        Set<EolPageId> pages = paged.stream().map(InsectGenusInfo::eolPage).collect(Collectors.toSet());
        assertThat(pages).as("fixture pages for the known ranks").isNotEmpty();

        assertThat(repository().getByEolPages(pages))
                .extracting(InsectGenusInfo::name)
                .containsExactlyInAnyOrderElementsOf(paged.stream().map(InsectGenusInfo::name).toList());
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
    default void getByFamilyName_rejectsNull() {
        assertThatThrownBy(() -> repository().getByFamilyName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("familyName");
    }

    @Test
    default void getByFamilyName_returnsGeneraWithMatchingFamilyName() {
        InsectFamilyName halictidae = InsectFamilyName.of("halictidae");

        List<InsectGenusInfo> results = repository().getByFamilyName(halictidae);

        assertThat(results)
                .extracting(InsectGenusInfo::name)
                .extracting(InsectGenusName::value)
                .contains("halictus");
    }

    @Test
    default void getByFamilyName_returnsEmptyForUnknownFamily() {
        InsectFamilyName unknown = InsectFamilyName.of("unobtainium-idae");

        List<InsectGenusInfo> results = repository().getByFamilyName(unknown);

        assertThat(results).isEmpty();
    }

    @Test
    default void getByFamilyNames_rejectsNull() {
        assertThatThrownBy(() -> repository().getByFamilyNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("familyNames");
    }

    @Test
    default void getByFamilyNames_returnsGeneraAcrossTheGivenFamilies() {
        List<InsectGenusInfo> result = repository().getByFamilyNames(Set.of(
                TestInsectsIdentifiers.InsectFamily.Papilionidae.name,
                TestInsectsIdentifiers.InsectFamily.Apidae.name));

        assertThat(result).extracting(InsectGenusInfo::name)
                .contains(
                        TestInsectsIdentifiers.InsectGenus.Battus.name,
                        TestInsectsIdentifiers.InsectGenus.Apis.name)
                .doesNotContain(TestInsectsIdentifiers.InsectGenus.Halictus.name);
        assertThat(result).allSatisfy(genus ->
                assertThat(genus.familyName()).isIn(
                        TestInsectsIdentifiers.InsectFamily.Papilionidae.name,
                        TestInsectsIdentifiers.InsectFamily.Apidae.name));
    }

}
