package com.naturalist.authority.eol.traits;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Behavioral contract for {@link EolTraitRepository.ReleaseRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 */
interface EolTraitReleaseRepositoryTest extends EntityRepositoryTest<EolTraitReleaseName, EolTraitRelease> {

    @Override
    EolTraitRepository.ReleaseRepository repository();

    @Override
    default TestEntitySource<EolTraitReleaseName, EolTraitRelease> source() {
        return db.getNamed(EolTraitReleaseTestEntitySource.class);
    }

    @Override
    default EolTraitReleaseName notFoundName() {
        return TestEolTraitIdentifiers.Releases.NotFound.name;
    }

    @Override
    default List<EolTraitReleaseName> knownEntityNames() {
        // The seed holds the one real release; the inherited cases need two known names, so an older one is added.
        EolTraitRelease older = olderRelease();
        if (source().getByName(older.name()).isEmpty()) {
            source().insert(older);
        }
        return List.of(TestEolTraitIdentifiers.Releases.June2026.name, older.name());
    }

    /** The older release the contract adds beside the seeded one; a database adapter writes the same one. */
    static EolTraitRelease olderRelease() {
        return release(LocalDate.of(2024, 2, 1), "10000001", Instant.parse("2026-06-01T00:00:00Z"));
    }

    private static EolTraitRelease release(LocalDate snapshot, String zenodoRecord, Instant importedAt) {
        return new EolTraitRelease(
                EolTraitReleaseName.forSnapshot(snapshot),
                snapshot,
                zenodoRecord,
                "fedcba9876543210fedcba9876543210",
                EolLicence.CC_BY_4_0,
                importedAt,
                10L,
                20L,
                5L,
                2L);
    }

    @Override
    default EolTraitRelease newEntity() {
        return release(LocalDate.of(2027, 1, 1), "10000002", Instant.parse("2027-01-01T00:00:00Z"));
    }

    @Override
    default EolTraitRelease ghostEntity() {
        return release(LocalDate.of(2027, 2, 2), "10000003", Instant.parse("2027-02-02T00:00:00Z"));
    }

    @Override
    default EolTraitRelease modifiedEntity(EolTraitRelease original) {
        Observer.forClass(EolTraitReleaseRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new EolTraitRelease(
                original.name(),
                original.snapshot(),
                original.zenodoRecord(),
                original.archiveMd5(),
                original.licence(),
                original.importedAt(),
                original.traitCount() + 1,
                original.metadataCount() + 1,
                original.inferredCount() + 1,
                original.resourceCount() + 1);
    }

    @Test
    default void getCurrent_isTheJune2026Release() {
        assertThat(repository().getCurrent()).map(EolTraitRelease::name)
                .contains(TestEolTraitIdentifiers.Releases.June2026.name);
    }

    @Test
    default void getCurrent_isTheLatestImport() {
        EolTraitRelease later = newEntity();
        repository().insert(later);

        assertThat(repository().getCurrent()).map(EolTraitRelease::name).contains(later.name());
    }
}
