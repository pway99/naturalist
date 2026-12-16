package com.naturalist.photos;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.FileName;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link PhotoRepository}: the inherited {@link EntityRepositoryTest} cases (ADR-002), an
 * ownerless public photo round-tripping, and the delete.
 */
interface PhotoRepositoryTest extends EntityRepositoryTest<PhotoId, Photo> {

    @Override
    PhotoRepository repository();

    @Override
    default TestEntitySource<PhotoId, Photo> source() {
        return db.getNamed(PhotoTestEntitySource.class);
    }

    @Override
    default PhotoId notFoundName() {
        return TestPhotosIdentifiers.Photo.NotFound.id;
    }

    @Override
    default List<PhotoId> knownEntityNames() {
        return List.of(
                TestPhotosIdentifiers.Photo.PatricksSwallowtail.id,
                TestPhotosIdentifiers.Photo.CataloguePipevine.id);
    }

    @Override
    default Photo newEntity() {
        return new Photo(
                PhotoId.create(),
                NaturalistName.of("patrick-way"),
                Instant.parse("2026-12-15T19:00:00Z"),
                FileName.of("a-new-photo.jpg"),
                Visibility.PRIVATE);
    }

    @Override
    default Photo ghostEntity() {
        return new Photo(
                PhotoId.create(),
                NaturalistName.of("patrick-way"),
                Instant.parse("2026-12-15T20:00:00Z"),
                FileName.of("a-photo-nobody-stored.jpg"),
                Visibility.PRIVATE);
    }

    @Override
    default Photo modifiedEntity(Photo original) {
        return new Photo(
                original.id(),
                NaturalistName.of("delia-durrell"),
                Instant.parse("2026-12-16T08:00:00Z"),
                FileName.of("changed.jpg"),
                Visibility.PUBLIC);
    }

    // =========================================================================
    // an ownerless public photo
    // =========================================================================

    @Test
    default void insert_aPublicPhotoWithNoOwner_readsBackWithNoOwner() {
        Photo catalogue = new Photo(
                PhotoId.create(),
                null,
                Instant.parse("2026-12-15T21:00:00Z"),
                FileName.of("catalogue.jpg"),
                Visibility.PUBLIC);

        repository().insert(catalogue);

        assertThat(repository().getByName(catalogue.id())).contains(catalogue);
    }

    @Test
    default void update_publishesAPrivatePhoto() {
        Photo stored = repository().getByName(TestPhotosIdentifiers.Photo.PatricksSwallowtail.id).orElseThrow();

        repository().update(stored.published());

        assertThat(repository().getByName(stored.id()).orElseThrow().visibility()).isEqualTo(Visibility.PUBLIC);
    }

    // =========================================================================
    // delete
    // =========================================================================

    @Test
    default void delete_nullId() {
        assertThatThrownBy(() -> repository().delete(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("id");
    }

    @Test
    default void delete_unknownId_isANoOp() {
        long before = source().entityStream().count();

        assertThatCode(() -> repository().delete(notFoundName())).doesNotThrowAnyException();

        assertThat(source().entityStream().count()).isEqualTo(before);
    }

    @Test
    default void delete_removesThePhoto() {
        repository().delete(TestPhotosIdentifiers.Photo.PatricksSwallowtail.id);

        assertThat(repository().getByName(TestPhotosIdentifiers.Photo.PatricksSwallowtail.id)).isEmpty();
        assertThat(repository().getByName(TestPhotosIdentifiers.Photo.DeliasPond.id)).isPresent();
    }

    // =========================================================================
    // deleteAll
    // =========================================================================

    @Test
    default void deleteAll_nullIds() {
        assertThatThrownBy(() -> repository().deleteAll(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("ids");
    }

    @Test
    default void deleteAll_emptyOrUnknownSet_isANoOp() {
        long before = source().entityStream().count();

        assertThatCode(() -> repository().deleteAll(Set.of())).doesNotThrowAnyException();
        assertThatCode(() -> repository().deleteAll(Set.of(notFoundName()))).doesNotThrowAnyException();

        assertThat(source().entityStream().count()).isEqualTo(before);
    }

    @Test
    default void deleteAll_removesTheKnownPhotosOnly() {
        repository().deleteAll(Set.of(
                TestPhotosIdentifiers.Photo.PatricksSwallowtail.id,
                TestPhotosIdentifiers.Photo.CataloguePipevine.id,
                notFoundName()));

        assertThat(repository().getByName(TestPhotosIdentifiers.Photo.PatricksSwallowtail.id)).isEmpty();
        assertThat(repository().getByName(TestPhotosIdentifiers.Photo.CataloguePipevine.id)).isEmpty();
        assertThat(repository().getByName(TestPhotosIdentifiers.Photo.DeliasPond.id)).isPresent();
    }
}
