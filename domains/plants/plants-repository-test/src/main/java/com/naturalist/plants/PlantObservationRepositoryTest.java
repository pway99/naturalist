package com.naturalist.plants;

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
 * Behavioral contract for {@link PlantRepository.ObservationRepository}.
 * Mirrors the insects field-observation contract, adapted to plant ranks.
 */
interface PlantObservationRepositoryTest
        extends EntityRepositoryTest<PlantObservationId, OrganismObservation<PlantObservationId, PlantRankName>> {

    NaturalistName PATRICK = NaturalistName.of("patrick-way");
    NaturalistName DELIA = NaturalistName.of("delia-durrell");

    @Override
    PlantRepository.ObservationRepository repository();

    @Override
    default TestEntitySource<PlantObservationId, OrganismObservation<PlantObservationId, PlantRankName>> source() {
        return db.getNamed(PlantObservationTestEntitySource.class);
    }

    @Override
    default PlantObservationId notFoundName() {
        return TestPlantsIdentifiers.FieldObservations.NotFound.id;
    }

    @Override
    default List<PlantObservationId> knownEntityNames() {
        return List.of(
                TestPlantsIdentifiers.FieldObservations.PatrickTomato,
                TestPlantsIdentifiers.FieldObservations.DeliaTomato);
    }

    @Override
    default OrganismObservation<PlantObservationId, PlantRankName> newEntity() {
        return new OrganismObservation<>(
                PlantObservationId.create(),
                PATRICK,
                TestPlantsIdentifiers.PlantGenera.Trifolium.name,
                Instant.parse("2026-07-10T09:00:00Z"),
                "new observation",
                null,
                null,
                null);
    }

    @Override
    default OrganismObservation<PlantObservationId, PlantRankName> ghostEntity() {
        return new OrganismObservation<>(
                PlantObservationId.create(),
                PATRICK,
                TestPlantsIdentifiers.PlantGenera.Trifolium.name,
                Instant.parse("2026-07-11T09:00:00Z"),
                null,
                null,
                null,
                null);
    }

    @Override
    default OrganismObservation<PlantObservationId, PlantRankName> modifiedEntity(
            OrganismObservation<PlantObservationId, PlantRankName> original) {
        Observer.forClass(PlantObservationRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new OrganismObservation<>(
                original.id(),
                DELIA,
                PlantSpeciesName.of("solanum-lycopersicum"),
                Instant.parse("2026-07-12T09:00:00Z"),
                "changed",
                "north bed",
                GridCell.of(1092, -2945),
                null);
    }

    @Test
    default void insertWithArea_readsBackTheSameCell() {
        GridCell cell = GridCell.of(1092, -2945);
        OrganismObservation<PlantObservationId, PlantRankName> entity = newEntity().withArea(cell);

        repository().insert(entity);

        OrganismObservation<PlantObservationId, PlantRankName> persisted = repository().getByName(entity.key()).orElseThrow();
        assertThat(persisted.area()).isEqualTo(cell);
        assertEntityEquals(persisted, entity);
    }

    @Test
    default void getByNaturalist_rejectsNull() {
        assertThatThrownBy(() -> repository().getByNaturalist(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("observedBy");
    }

    @Test
    default void getByNaturalist_returnsOnlyThatNaturalistsObservations() {
        List<OrganismObservation<PlantObservationId, PlantRankName>> results = repository().getByNaturalist(PATRICK);
        assertThat(results).isNotEmpty();
        assertThat(results).allMatch(o -> o.observedBy().equals(PATRICK));
    }

    @Test
    default void getByNaturalistAndSubjects_matchesNaturalistAndSubject() {
        List<OrganismObservation<PlantObservationId, PlantRankName>> results = repository().getByNaturalistAndSubjects(
                PATRICK, Set.of(PlantSpeciesName.of("solanum-lycopersicum")));
        assertThat(results).isNotEmpty();
        assertThat(results).allMatch(o -> o.observedBy().equals(PATRICK)
                && o.subject().equals(PlantSpeciesName.of("solanum-lycopersicum")));
    }

    @Test
    default void getByNaturalistAndSubjects_excludesOtherNaturalists() {
        // delia also observed solanum-lycopersicum; patrick's query must not return hers.
        List<OrganismObservation<PlantObservationId, PlantRankName>> results = repository().getByNaturalistAndSubjects(
                PATRICK, Set.of(PlantSpeciesName.of("solanum-lycopersicum")));
        assertThat(results).noneMatch(o -> o.observedBy().equals(DELIA));
    }

    @Test
    default void getByNaturalistAndSubjects_rejectsNullNaturalist() {
        assertThatThrownBy(() -> repository().getByNaturalistAndSubjects(null, Set.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("observedBy");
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
        OrganismObservation<PlantObservationId, PlantRankName> first = newEntity();
        OrganismObservation<PlantObservationId, PlantRankName> second = newEntity();
        repository().insert(first);
        repository().insert(second);

        repository().deleteAll(Set.of(first.id(), second.id(), notFoundName()));

        assertThat(repository().getByName(first.id())).isEmpty();
        assertThat(repository().getByName(second.id())).isEmpty();
        assertThat(repository().getByName(knownEntityNames().getFirst())).isPresent();
    }
}
