package com.naturalist.vertebrates;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.OrganismObservation;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link VertebrateRepository.ObservationRepository}.
 */
interface VertebrateObservationRepositoryTest
        extends EntityRepositoryTest<VertebrateObservationId, OrganismObservation<VertebrateObservationId, VertebrateRankName>> {

    NaturalistName OBSERVER = NaturalistName.of("test-observer");
    NaturalistName OTHER = NaturalistName.of("other-observer");

    @Override
    VertebrateRepository.ObservationRepository repository();

    /** The seed holds none; the two test-only ones are paged one at a time. */
    @Override
    default int pageSize() {
        return 1;
    }

    @Override
    default TestEntitySource<VertebrateObservationId, OrganismObservation<VertebrateObservationId, VertebrateRankName>> source() {
        return db.getNamed(VertebrateObservationTestEntitySource.class);
    }

    @Override
    default VertebrateObservationId notFoundName() {
        return TestVertebratesIdentifiers.TestOnly.absentObservation;
    }

    @Override
    default List<VertebrateObservationId> knownEntityNames() {
        return List.of(
                TestVertebratesIdentifiers.TestOnly.observation,
                TestVertebratesIdentifiers.TestOnly.secondObservation);
    }

    @Override
    default OrganismObservation<VertebrateObservationId, VertebrateRankName> newEntity() {
        return new OrganismObservation<>(
                VertebrateObservationId.create(),
                OBSERVER,
                TestVertebratesIdentifiers.VertebrateGenera.Sceloporus.name,
                Instant.parse("2026-07-10T09:00:00Z"),
                "new observation",
                null,
                null,
                null);
    }

    @Override
    default OrganismObservation<VertebrateObservationId, VertebrateRankName> ghostEntity() {
        return new OrganismObservation<>(
                VertebrateObservationId.create(),
                OBSERVER,
                TestVertebratesIdentifiers.VertebrateGenera.Sceloporus.name,
                Instant.parse("2026-07-11T09:00:00Z"),
                null,
                null,
                null,
                null);
    }

    @Override
    default OrganismObservation<VertebrateObservationId, VertebrateRankName> modifiedEntity(
            OrganismObservation<VertebrateObservationId, VertebrateRankName> original) {
        Observer.forClass(VertebrateObservationRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new OrganismObservation<>(
                original.id(),
                OTHER,
                TestVertebratesIdentifiers.Species.SceloporusOccidentalis.name,
                Instant.parse("2026-07-12T09:00:00Z"),
                "changed",
                "north bed",
                GridCell.of(1092, -2945),
                null);
    }

    @Test
    default void insertWithArea_readsBackTheSameCell() {
        GridCell cell = GridCell.of(1092, -2945);
        OrganismObservation<VertebrateObservationId, VertebrateRankName> entity = newEntity().withArea(cell);

        repository().insert(entity);

        OrganismObservation<VertebrateObservationId, VertebrateRankName> persisted = repository().getByName(entity.key()).orElseThrow();
        assertThat(persisted.area()).isEqualTo(cell);
        assertEntityEquals(persisted, entity);
    }

    // =========================================================================
    // deleteAll
    // =========================================================================

    @Test
    default void deleteAll_rejectsNull() {
        assertThatThrownBy(() -> repository().deleteAll(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("ids");
    }

    @Test
    default void deleteAll_emptyOrUnknownSet_isANoOp() {
        repository().deleteAll(Set.of());
        repository().deleteAll(Set.of(notFoundName()));

        assertThat(repository().getByName(knownEntityNames().getFirst())).isPresent();
    }

    @Test
    default void deleteAll_removesOnlyThoseObservations() {
        OrganismObservation<VertebrateObservationId, VertebrateRankName> first = newEntity();
        OrganismObservation<VertebrateObservationId, VertebrateRankName> second = newEntity();
        repository().insert(first);
        repository().insert(second);

        repository().deleteAll(Set.of(first.id(), second.id(), notFoundName()));

        assertThat(repository().getByName(first.id())).isEmpty();
        assertThat(repository().getByName(second.id())).isEmpty();
        assertThat(repository().getByName(knownEntityNames().getFirst())).isPresent();
    }
}
