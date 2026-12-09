package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Behavioral contract for {@link EolHierarchyRepository.ReleaseRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 */
interface EolHierarchyReleaseRepositoryTest extends EntityRepositoryTest<EolReleaseName, EolHierarchyRelease> {

    @Override
    EolHierarchyRepository.ReleaseRepository repository();

    @Override
    default TestEntitySource<EolReleaseName, EolHierarchyRelease> source() {
        return db.getNamed(EolHierarchyReleaseTestEntitySource.class);
    }

    @Override
    default EolReleaseName notFoundName() {
        return TestEolHierarchyIdentifiers.Releases.NotFound.name;
    }

    @Override
    default List<EolReleaseName> knownEntityNames() {
        // The seed holds the one real release; the inherited cases need two known names, so an older one is added.
        EolHierarchyRelease older = olderRelease();
        if (source().getByName(older.name()).isEmpty()) {
            source().insert(older);
        }
        return List.of(TestEolHierarchyIdentifiers.Releases.Dh32.name, older.name());
    }

    /** The older release the contract adds beside the seeded one; a database adapter writes the same one. */
    static EolHierarchyRelease olderRelease() {
        return new EolHierarchyRelease(
                EolReleaseName.forVersion("3.1"),
                "3.1",
                "18341001",
                "fedcba9876543210fedcba9876543210",
                Instant.parse("2026-06-01T00:00:00Z"),
                2_000_000L,
                1_500_000L);
    }

    @Override
    default EolHierarchyRelease newEntity() {
        return new EolHierarchyRelease(
                EolReleaseName.forVersion("3.3"),
                "3.3",
                "18341999",
                "0123456789abcdef0123456789abcdef",
                Instant.parse("2027-01-01T00:00:00Z"),
                10L,
                5L);
    }

    @Override
    default EolHierarchyRelease ghostEntity() {
        return new EolHierarchyRelease(
                EolReleaseName.forVersion("9.8"),
                "9.8",
                "18341998",
                "0123456789abcdef0123456789abcdef",
                Instant.parse("2027-01-01T00:00:00Z"),
                10L,
                5L);
    }

    @Override
    default EolHierarchyRelease modifiedEntity(EolHierarchyRelease original) {
        Observer.forClass(EolHierarchyReleaseRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new EolHierarchyRelease(
                original.name(),
                original.version(),
                original.zenodoRecord(),
                original.archiveMd5(),
                original.importedAt(),
                original.taxonCount() + 1,
                original.synonymCount());
    }

    @Test
    default void getCurrent_isDh32() {
        assertThat(repository().getCurrent()).map(EolHierarchyRelease::name)
                .contains(TestEolHierarchyIdentifiers.Releases.Dh32.name);
    }

    @Test
    default void getCurrent_isTheLatestImport() {
        EolHierarchyRelease later = newEntity();
        repository().insert(later);

        assertThat(repository().getCurrent()).map(EolHierarchyRelease::name).contains(later.name());
    }
}
