package com.naturalist.arachnids;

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
 * Behavioral contract for {@link ArachnidRepository.ObservationRepository}.
 * Mirrors the plants field-observation contract, adapted to arachnid ranks.
 */
interface ArachnidObservationRepositoryTest
        extends EntityRepositoryTest<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>> {

    NaturalistName PATRICK = NaturalistName.of("patrick-way");
    NaturalistName DELIA = NaturalistName.of("delia-durrell");

    @Override
    ArachnidRepository.ObservationRepository repository();

    /** The seed holds one record; with the test-only second entity there are two, paged one at a time. */
    @Override
    default int pageSize() {
        return 1;
    }

    @Override
    default TestEntitySource<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>> source() {
        return db.getNamed(ArachnidObservationTestEntitySource.class);
    }

    @Override
    default ArachnidObservationId notFoundName() {
        return TestArachnidsIdentifiers.FieldObservations.NotFound.id;
    }

    @Override
    default List<ArachnidObservationId> knownEntityNames() {
        return List.of(
                TestArachnidsIdentifiers.FieldObservations.PatrickCrabSpider,
                TestArachnidsIdentifiers.TestOnly.observation);
    }

    @Override
    default OrganismObservation<ArachnidObservationId, ArachnidRankName> newEntity() {
        return new OrganismObservation<>(
                ArachnidObservationId.create(),
                PATRICK,
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
                Instant.parse("2026-07-10T09:00:00Z"),
                "new observation",
                null,
                null,
                null);
    }

    @Override
    default OrganismObservation<ArachnidObservationId, ArachnidRankName> ghostEntity() {
        return new OrganismObservation<>(
                ArachnidObservationId.create(),
                PATRICK,
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
                Instant.parse("2026-07-11T09:00:00Z"),
                null,
                null,
                null,
                null);
    }

    @Override
    default OrganismObservation<ArachnidObservationId, ArachnidRankName> modifiedEntity(
            OrganismObservation<ArachnidObservationId, ArachnidRankName> original) {
        Observer.forClass(ArachnidObservationRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new OrganismObservation<>(
                original.id(),
                DELIA,
                TestArachnidsIdentifiers.Species.MisumessusOblongus.name,
                Instant.parse("2026-07-12T09:00:00Z"),
                "changed",
                "north bed",
                GridCell.of(1092, -2945),
                null);
    }

    @Test
    default void insertWithArea_readsBackTheSameCell() {
        GridCell cell = GridCell.of(1092, -2945);
        OrganismObservation<ArachnidObservationId, ArachnidRankName> entity = newEntity().withArea(cell);

        repository().insert(entity);

        OrganismObservation<ArachnidObservationId, ArachnidRankName> persisted = repository().getByName(entity.key()).orElseThrow();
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
        OrganismObservation<ArachnidObservationId, ArachnidRankName> first = newEntity();
        OrganismObservation<ArachnidObservationId, ArachnidRankName> second = newEntity();
        repository().insert(first);
        repository().insert(second);

        repository().deleteAll(Set.of(first.id(), second.id(), notFoundName()));

        assertThat(repository().getByName(first.id())).isEmpty();
        assertThat(repository().getByName(second.id())).isEmpty();
        assertThat(repository().getByName(knownEntityNames().getFirst())).isPresent();
    }
}
