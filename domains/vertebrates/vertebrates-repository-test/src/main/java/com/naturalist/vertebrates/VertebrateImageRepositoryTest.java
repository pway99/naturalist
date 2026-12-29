package com.naturalist.vertebrates;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.photos.PhotoId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link VertebrateRepository.ImageRepository}. Attachment is by the image's typed
 * {@link OrganismImage#parentName()}, resolved at whichever rank the identification supported.
 */
interface VertebrateImageRepositoryTest
        extends EntityRepositoryTest<VertebrateImageId, OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> {

    @Override
    VertebrateRepository.ImageRepository repository();

    /** The seed holds none; the two test-only ones are paged one at a time. */
    @Override
    default int pageSize() {
        return 1;
    }

    @Override
    default TestEntitySource<VertebrateImageId, OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> source() {
        return db.getNamed(VertebrateImageTestEntitySource.class);
    }

    @Override
    default VertebrateImageId notFoundName() {
        return TestVertebratesIdentifiers.TestOnly.absentImage;
    }

    @Override
    default List<VertebrateImageId> knownEntityNames() {
        return List.of(
                TestVertebratesIdentifiers.TestOnly.image,
                TestVertebratesIdentifiers.TestOnly.secondImage);
    }

    @Override
    default OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> newEntity() {
        return new OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>(
                VertebrateImageId.create(),
                TestVertebratesIdentifiers.VertebrateGenera.Sceloporus.name,
                Instant.parse("2026-07-10T09:00:00Z"),
                PhotoId.create(),
                null);
    }

    @Override
    default OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> ghostEntity() {
        return new OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>(
                VertebrateImageId.create(),
                TestVertebratesIdentifiers.VertebrateGenera.Sceloporus.name,
                Instant.parse("2026-07-11T09:00:00Z"),
                PhotoId.create(),
                null);
    }

    @Override
    default OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> modifiedEntity(
            OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> original) {
        Observer.forClass(VertebrateImageRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>(
                original.id(),
                TestVertebratesIdentifiers.VertebrateGenera.Sceloporus.name,
                Instant.parse("2026-07-12T09:00:00Z"),
                PhotoId.create(),
                null);
    }

    @Test
    default void getByParentName_rejectsNull() {
        assertThatThrownBy(() -> repository().getByParentName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("parentName");
    }

    @Test
    default void getByParentName_returnsTheImagesForThatParent() {
        List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> results = repository().getByParentName(
                TestVertebratesIdentifiers.Species.SceloporusOccidentalis.name);

        assertThat(results).extracting(OrganismImage::id)
                .containsExactly(TestVertebratesIdentifiers.TestOnly.image);
    }

    @Test
    default void getByParentName_parentWithNoImages_returnsEmpty() {
        List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> results = repository().getByParentName(
                TestVertebratesIdentifiers.VertebrateFamilies.Corvidae.name);

        assertThat(results).isEmpty();
    }

    @Test
    default void getByParentName_unknownParent_returnsEmpty() {
        List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> results = repository().getByParentName(
                TestVertebratesIdentifiers.VertebrateGenera.NotFound.name);

        assertThat(results).isEmpty();
    }

    @Test
    default void getByParentNames_rejectsNull() {
        assertThatThrownBy(() -> repository().getByParentNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("parentNames");
    }

    @Test
    default void getByParentNames_returnsImagesAcrossTheGivenParents() {
        List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> results = repository().getByParentNames(Set.of(
                TestVertebratesIdentifiers.Species.SceloporusOccidentalis.name,
                TestVertebratesIdentifiers.VertebrateGenera.Sceloporus.name,
                TestVertebratesIdentifiers.Species.NotFound.name));

        assertThat(results.stream().map(OrganismImage::id))
                .contains(TestVertebratesIdentifiers.TestOnly.image);
        assertThat(results).allSatisfy(image -> assertThat(image.parentName()).isIn(
                TestVertebratesIdentifiers.Species.SceloporusOccidentalis.name,
                TestVertebratesIdentifiers.VertebrateGenera.Sceloporus.name));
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
    default void deleteAll_removesOnlyThoseImages() {
        OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> first = newEntity();
        OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> second = newEntity();
        repository().insert(first);
        repository().insert(second);

        repository().deleteAll(Set.of(first.id(), second.id(), notFoundName()));

        assertThat(repository().getByName(first.id())).isEmpty();
        assertThat(repository().getByName(second.id())).isEmpty();
        assertThat(repository().getByName(knownEntityNames().getFirst())).isPresent();
    }
}
