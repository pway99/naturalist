package com.naturalist.arachnids;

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
 * Behavioral contract for {@link ArachnidRepository.ImageRepository}. Mirrors the plants
 * image contract, adapted to arachnid ranks: attachment is by the image's typed
 * {@link OrganismImage#parentName()}, resolved at whichever rank the identification supported.
 */
interface ArachnidImageRepositoryTest
        extends EntityRepositoryTest<ArachnidImageId, OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> {

    @Override
    ArachnidRepository.ImageRepository repository();

    /** The seed holds one record; with the test-only second entity there are two, paged one at a time. */
    @Override
    default int pageSize() {
        return 1;
    }

    @Override
    default TestEntitySource<ArachnidImageId, OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> source() {
        return db.getNamed(ArachnidImageTestEntitySource.class);
    }

    @Override
    default ArachnidImageId notFoundName() {
        return TestArachnidsIdentifiers.Species.NotFound.imageId;
    }

    @Override
    default List<ArachnidImageId> knownEntityNames() {
        return List.of(
                TestArachnidsIdentifiers.Species.MisumessusOblongus.Images.GreenCrabSpider,
                TestArachnidsIdentifiers.TestOnly.image);
    }

    @Override
    default OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> newEntity() {
        return new OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>(
                ArachnidImageId.create(),
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
                Instant.parse("2026-07-10T09:00:00Z"),
                PhotoId.create(),
                null);
    }

    @Override
    default OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> ghostEntity() {
        return new OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>(
                ArachnidImageId.create(),
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
                Instant.parse("2026-07-11T09:00:00Z"),
                PhotoId.create(),
                null);
    }

    @Override
    default OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> modifiedEntity(
            OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> original) {
        Observer.forClass(ArachnidImageRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>(
                original.id(),
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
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
        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> results = repository().getByParentName(
                TestArachnidsIdentifiers.Species.MisumessusOblongus.name);

        assertThat(results).extracting(OrganismImage::id)
                .containsExactly(TestArachnidsIdentifiers.Species.MisumessusOblongus.Images.GreenCrabSpider);
    }

    @Test
    default void getByParentName_parentWithNoImages_returnsEmpty() {
        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> results = repository().getByParentName(
                TestArachnidsIdentifiers.ArachnidFamilies.Lycosidae.name);

        assertThat(results).isEmpty();
    }

    @Test
    default void getByParentName_unknownParent_returnsEmpty() {
        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> results = repository().getByParentName(
                TestArachnidsIdentifiers.ArachnidGenera.NotFound.name);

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
        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> results = repository().getByParentNames(Set.of(
                TestArachnidsIdentifiers.Species.MisumessusOblongus.name,
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name,
                TestArachnidsIdentifiers.Species.NotFound.name));

        assertThat(results.stream().map(OrganismImage::id))
                .contains(TestArachnidsIdentifiers.Species.MisumessusOblongus.Images.GreenCrabSpider);
        assertThat(results).allSatisfy(image -> assertThat(image.parentName()).isIn(
                TestArachnidsIdentifiers.Species.MisumessusOblongus.name,
                TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name));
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
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> first = newEntity();
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> second = newEntity();
        repository().insert(first);
        repository().insert(second);

        repository().deleteAll(Set.of(first.id(), second.id(), notFoundName()));

        assertThat(repository().getByName(first.id())).isEmpty();
        assertThat(repository().getByName(second.id())).isEmpty();
        assertThat(repository().getByName(knownEntityNames().getFirst())).isPresent();
    }
}
