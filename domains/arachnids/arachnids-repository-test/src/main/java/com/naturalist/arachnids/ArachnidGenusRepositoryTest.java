package com.naturalist.arachnids;

import com.naturalist.RandomValue;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link ArachnidRepository.GenusRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 * Supplies ArachnidGenus-specific identity constants and entity construction.
 */
interface ArachnidGenusRepositoryTest
        extends EntityRepositoryTest<ArachnidGenusName, ArachnidGenus> {

    @Override
    ArachnidRepository.GenusRepository repository();


    @Override
    default TestEntitySource<ArachnidGenusName, ArachnidGenus> source() {
        return db.getNamed(ArachnidGenusTestEntitySource.class);
    }

    @Override
    default ArachnidGenusName notFoundName() {
        return TestArachnidsIdentifiers.ArachnidGenera.NotFound.name;
    }

    @Override
    default List<ArachnidGenusName> knownEntityNames() {
        return List.of(
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
                TestArachnidsIdentifiers.ArachnidGenera.Argiope.name);
    }

    @Override
    default ArachnidGenus newEntity() {
        return new ArachnidGenus(
                ArachnidGenusName.of("test-genus-xx"),
                TestArachnidsIdentifiers.ArachnidFamilies.Lycosidae.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                TaxonomicGenus.of("Genus" + RandomValue.string()),
                description(),
                Set.of());
    }

    @Override
    default ArachnidGenus ghostEntity() {
        // FK check is skipped because EntityNotFoundException fires first on
        // update; familyName slug here does not need to resolve.
        return new ArachnidGenus(
                ArachnidGenusName.of("test-ghost-xx"),
                ArachnidFamilyName.of("test-ghost-family-xx"),
                TaxonomicFamily.of("Family" + RandomValue.string()),
                TaxonomicGenus.of("Genus" + RandomValue.string()),
                description(),
                Set.of());
    }

    @Override
    default ArachnidGenus modifiedEntity(ArachnidGenus original) {
        Observer.forClass(ArachnidGenusRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new ArachnidGenus(
                original.name(),
                TestArachnidsIdentifiers.ArachnidFamilies.Lycosidae.name,
                TaxonomicFamily.of("Family" + RandomValue.string()),
                TaxonomicGenus.of("Genus" + RandomValue.string()),
                description(),
                Set.of(CommonName.of("alt-" + RandomValue.string())));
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
        List<ArachnidGenus> results = repository().getByFamilyName(
                TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name);

        assertThat(results)
                .extracting(ArachnidGenus::name)
                .containsExactly(TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name);
    }

    @Test
    default void getByFamilyName_returnsEmptyForUnknownFamily() {
        List<ArachnidGenus> results = repository().getByFamilyName(
                TestArachnidsIdentifiers.ArachnidFamilies.NotFound.name);

        assertThat(results).isEmpty();
    }

    @Test
    default void getByFamilyNames_rejectsNull() {
        assertThatThrownBy(() -> repository().getByFamilyNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("familyNames");
    }

    @Test
    default void getByFamilyNames_partialMatch_returnsOnlyKnownFamilies() {
        List<ArachnidGenus> results = repository().getByFamilyNames(Set.of(
                TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name,
                TestArachnidsIdentifiers.ArachnidFamilies.Salticidae.name,
                TestArachnidsIdentifiers.ArachnidFamilies.NotFound.name));

        assertThat(results)
                .extracting(ArachnidGenus::name)
                .contains(TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
                        TestArachnidsIdentifiers.ArachnidGenera.Phidippus.name);
        assertThat(results).allSatisfy(genus -> assertThat(genus.familyName()).isIn(
                TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name,
                TestArachnidsIdentifiers.ArachnidFamilies.Salticidae.name));
    }
}
