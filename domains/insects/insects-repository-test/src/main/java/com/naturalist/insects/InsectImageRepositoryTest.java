package com.naturalist.insects;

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
 * Behavioral contract for {@link InsectRepository.ImageRepository}. Attachment is by
 * the image's typed {@link OrganismImage#parentName()}, resolved at whichever rank the
 * identification supported — mirrored by the plants image contract.
 */
interface InsectImageRepositoryTest
        extends EntityRepositoryTest<InsectImageId, OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> {

    @Override
    InsectRepository.ImageRepository repository();

    @Override
    default TestEntitySource<InsectImageId, OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> source() {
        return db.getNamed(InsectImageTestEntitySource.class);
    }

    @Override
    default InsectImageId notFoundName() {
        return TestInsectsIdentifiers.InsectSpecies.NotFound.imageId;
    }

    @Override
    default List<InsectImageId> knownEntityNames() {
        return List.of(
                TestInsectsIdentifiers.InsectGenus.Empoasca.Images.Img9047.id,
                TestInsectsIdentifiers.InsectGenus.Empoasca.Images.Img9048.id);
    }

    @Override
    default OrganismImage<InsectImageId, InsectObservationId, InsectRankName> newEntity() {
        return new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(),
                TestInsectsIdentifiers.InsectGenus.Empoasca.name,
                Instant.parse("2026-07-10T09:00:00Z"),
                PhotoId.create(),
                null);
    }

    @Override
    default OrganismImage<InsectImageId, InsectObservationId, InsectRankName> ghostEntity() {
        return new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(),
                TestInsectsIdentifiers.InsectGenus.Empoasca.name,
                Instant.parse("2026-07-11T09:00:00Z"),
                PhotoId.create(),
                null);
    }

    @Override
    default OrganismImage<InsectImageId, InsectObservationId, InsectRankName> modifiedEntity(
            OrganismImage<InsectImageId, InsectObservationId, InsectRankName> original) {
        Observer.forClass(InsectImageRepositoryTest.class).arguments("modifiedEntity", i -> i
                .observable(original, "original"))
                .throwWhenInvalid();
        return new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                original.id(),
                TestInsectsIdentifiers.InsectGenus.Empoasca.name,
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
    default void getByParentName_returnsAllImagesForThatParent() {
        List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> results = repository().getByParentName(
                TestInsectsIdentifiers.InsectGenus.Empoasca.name);

        assertThat(results).hasSizeGreaterThanOrEqualTo(2);
        assertThat(results)
                .allMatch(image -> image.parentName()
                        .equals(TestInsectsIdentifiers.InsectGenus.Empoasca.name));
        assertThat(results.stream().map(OrganismImage::id))
                .contains(
                        TestInsectsIdentifiers.InsectGenus.Empoasca.Images.Img9047.id,
                        TestInsectsIdentifiers.InsectGenus.Empoasca.Images.Img9048.id);
    }

    @Test
    default void getByParentName_parentWithNoImages_returnsEmpty() {
        // apis-mellifera is catalogued but carries no photographs.
        List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> results = repository().getByParentName(
                TestInsectsIdentifiers.InsectSpecies.ApisMellifera.name);

        assertThat(results).isEmpty();
    }

    @Test
    default void getByParentName_unknownParent_returnsEmpty() {
        List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> results = repository().getByParentName(TestInsectsIdentifiers.InsectSpecies.NotFound.name);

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
        List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> results = repository().getByParentNames(Set.of(
                TestInsectsIdentifiers.InsectGenus.Empoasca.name,
                TestInsectsIdentifiers.InsectSpecies.ColiasEurytheme.name));

        assertThat(results.stream().map(OrganismImage::id))
                .contains(
                        TestInsectsIdentifiers.InsectGenus.Empoasca.Images.Img9047.id,
                        TestInsectsIdentifiers.InsectGenus.Empoasca.Images.Img9048.id);
        assertThat(results).allSatisfy(image ->
                assertThat(image.parentName()).isIn(
                        TestInsectsIdentifiers.InsectGenus.Empoasca.name,
                        TestInsectsIdentifiers.InsectSpecies.ColiasEurytheme.name));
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
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> first = newEntity();
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> second = newEntity();
        repository().insert(first);
        repository().insert(second);

        repository().deleteAll(Set.of(first.id(), second.id(), notFoundName()));

        assertThat(repository().getByName(first.id())).isEmpty();
        assertThat(repository().getByName(second.id())).isEmpty();
        assertThat(repository().getByName(knownEntityNames().getFirst())).isPresent();
    }
}
