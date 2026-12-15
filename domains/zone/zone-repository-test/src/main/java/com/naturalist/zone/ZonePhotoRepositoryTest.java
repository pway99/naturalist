package com.naturalist.zone;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.FileName;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link ZoneRepository.PhotoRepository}: the inherited {@link EntityRepositoryTest} cases
 * (ADR-002), the foreign key to the zone, the ordered {@code getByZone} and the delete.
 */
interface ZonePhotoRepositoryTest extends EntityRepositoryTest<ZonePhotoId, ZonePhoto> {

    @Override
    ZoneRepository.PhotoRepository repository();

    @Override
    default TestEntitySource<ZonePhotoId, ZonePhoto> source() {
        return db.getNamed(ZonePhotoTestEntitySource.class);
    }

    @Override
    default ZonePhotoId notFoundName() {
        return TestZoneIdentifiers.Photo.NotFound.id;
    }

    @Override
    default List<ZonePhotoId> knownEntityNames() {
        return List.of(
                TestZoneIdentifiers.Photo.BackyardApril.id,
                TestZoneIdentifiers.Photo.Box1May.id);
    }

    @Override
    default ZonePhoto newEntity() {
        return new ZonePhoto(
                ZonePhotoId.create(),
                TestZoneIdentifiers.Zone.Box1.id,
                LocalDate.of(2026, 6, 1),
                Instant.parse("2026-06-01T19:00:00Z"),
                FileName.of("box-1-june.jpg"));
    }

    @Override
    default ZonePhoto ghostEntity() {
        return new ZonePhoto(
                ZonePhotoId.create(),
                TestZoneIdentifiers.Zone.Box1.id,
                LocalDate.of(2026, 6, 2),
                Instant.parse("2026-06-02T19:00:00Z"),
                FileName.of("a-photo-nobody-stored.jpg"));
    }

    @Override
    default ZonePhoto modifiedEntity(ZonePhoto original) {
        return new ZonePhoto(
                original.id(),
                TestZoneIdentifiers.Zone.Backyard.id,
                LocalDate.of(2026, 7, 4),
                Instant.parse("2026-07-04T10:00:00Z"),
                FileName.of("changed.jpg"));
    }

    // =========================================================================
    // foreign key
    // =========================================================================

    @Test
    default void insert_photoOfAnUnknownZone_throwsForeignKeyConstraintException() {
        ZonePhoto orphan = new ZonePhoto(
                ZonePhotoId.create(),
                TestZoneIdentifiers.Zone.NotFound.id,
                LocalDate.of(2026, 6, 1),
                Instant.parse("2026-06-01T19:00:00Z"),
                FileName.of("orphan.jpg"));

        assertThatThrownBy(() -> repository().insert(orphan))
                .isInstanceOf(ForeignKeyConstraintException.class);
    }

    // =========================================================================
    // getByZone
    // =========================================================================

    @Test
    default void getByZone_nullZone() {
        assertThatThrownBy(() -> repository().getByZone(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("zone");
    }

    @Test
    default void getByZone_unknownZone_returnsEmpty() {
        assertThat(repository().getByZone(TestZoneIdentifiers.Zone.NotFound.id)).isEmpty();
    }

    @Test
    default void getByZone_zoneWithNoPhotos_returnsEmpty() {
        assertThat(repository().getByZone(TestZoneIdentifiers.Zone.DeliaPond.id)).isEmpty();
    }

    /** The newest day first; of two on one day, the one added later first; and none of Box 1's. */
    @Test
    default void getByZone_newestTakenOnFirst() {
        assertThat(repository().getByZone(TestZoneIdentifiers.Zone.Backyard.id))
                .extracting(ZonePhoto::id)
                .containsExactly(
                        TestZoneIdentifiers.Photo.BackyardMayEvening.id,
                        TestZoneIdentifiers.Photo.BackyardMayMorning.id,
                        TestZoneIdentifiers.Photo.BackyardApril.id);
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
        repository().delete(TestZoneIdentifiers.Photo.BackyardApril.id);

        assertThat(repository().getByName(TestZoneIdentifiers.Photo.BackyardApril.id)).isEmpty();
        assertThat(repository().getByName(TestZoneIdentifiers.Photo.BackyardMayMorning.id)).isPresent();
    }
}
