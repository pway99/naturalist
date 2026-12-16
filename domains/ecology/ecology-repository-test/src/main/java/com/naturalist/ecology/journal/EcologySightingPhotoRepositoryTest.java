package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.photos.PhotoId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link JournalRepository.SightingPhotoRepository}: the inherited
 * {@link EntityRepositoryTest} cases (ADR-002), the share round trip, the foreign key to the sighting, the batched
 * {@code getBySightings}, the review queue's {@code getByShareStatus} and the delete.
 */
interface EcologySightingPhotoRepositoryTest extends EntityRepositoryTest<SightingPhotoId, SightingPhoto> {

    @Override
    JournalRepository.SightingPhotoRepository repository();

    @Override
    default TestEntitySource<SightingPhotoId, SightingPhoto> source() {
        return db.getNamed(EcologySightingPhotoTestEntitySource.class);
    }

    @Override
    default SightingPhotoId notFoundName() {
        return TestEcologyIdentifiers.NotFound.photo;
    }

    @Override
    default List<SightingPhotoId> knownEntityNames() {
        return List.of(
                TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id,
                TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id);
    }

    @Override
    default SightingPhoto newEntity() {
        return new SightingPhoto(
                SightingPhotoId.create(),
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id,
                Instant.parse("2026-04-06T20:35:00Z"),
                PhotoId.create(),
                List.of(),
                null);
    }

    @Override
    default SightingPhoto ghostEntity() {
        return new SightingPhoto(
                SightingPhotoId.create(),
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id,
                Instant.parse("2026-04-06T20:36:00Z"),
                PhotoId.create(),
                List.of(),
                null);
    }

    @Override
    default SightingPhoto modifiedEntity(SightingPhoto original) {
        return new SightingPhoto(
                original.id(),
                TestEcologyIdentifiers.Sightings.SchoolVisitBee.id,
                Instant.parse("2026-05-02T18:10:00Z"),
                PhotoId.create(),
                List.of(),
                null);
    }

    // =========================================================================
    // tags
    // =========================================================================

    @Test
    default void update_replacesTheTags_readsThemBack() {
        List<EntityRef> participants = db.getNamed(EcologySightingTestEntitySource.class)
                .getByName(TestEcologyIdentifiers.Sightings.PipevineLarvae.id).orElseThrow()
                .participants().stream().map(Participant::subject).toList();
        SightingPhoto photo = newEntity().withShows(List.of(participants.get(0)));
        repository().insert(photo);

        repository().update(photo.withShows(participants));

        assertThat(repository().getBySightings(Set.of(photo.sightingId())))
                .filteredOn(read -> read.id().equals(photo.id()))
                .singleElement()
                .extracting(SightingPhoto::shows)
                .isEqualTo(participants);
    }

    /** The tags go with their photo: the same photo written again afterwards reads back only its new tags. */
    @Test
    default void deleteBySighting_ofAPhotoWithTags_removesBoth() {
        List<EntityRef> participants = db.getNamed(EcologySightingTestEntitySource.class)
                .getByName(TestEcologyIdentifiers.Sightings.PipevineLarvae.id).orElseThrow()
                .participants().stream().map(Participant::subject).toList();
        SightingPhoto photo = newEntity().withShows(participants);
        repository().insert(photo);

        repository().deleteBySighting(photo.sightingId());

        assertThat(repository().getByName(photo.id())).isEmpty();
        SightingPhoto again = photo.withShows(List.of(participants.get(0)));
        repository().insert(again);
        assertThat(repository().getByName(photo.id())).get().extracting(SightingPhoto::shows)
                .isEqualTo(List.of(participants.get(0)));
    }

    // =========================================================================
    // share
    // =========================================================================

    /** Every share field is written and read back: subject, status, both instants and the note. */
    @Test
    default void insert_withAShare_readsEveryShareFieldBack() {
        PhotoShare share = new PhotoShare(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, ShareStatus.RETURNED,
                Instant.parse("2026-04-07T08:00:00Z"), Instant.parse("2026-04-08T09:30:00Z"),
                "The larva is out of focus.");
        SightingPhoto photo = newEntity().withShows(List.of(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL)).withShare(share);

        repository().insert(photo);

        assertThat(repository().getByName(photo.id())).get().extracting(SightingPhoto::share).isEqualTo(share);
    }

    @Test
    default void update_setsAndClearsTheShare() {
        SightingPhoto photo = newEntity().withShows(List.of(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL));
        repository().insert(photo);
        PhotoShare share = PhotoShare.submitted(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                Instant.parse("2026-04-07T08:00:00Z"));

        repository().update(photo.withShare(share));
        assertThat(repository().getBySightings(Set.of(photo.sightingId())))
                .filteredOn(read -> read.id().equals(photo.id()))
                .singleElement()
                .extracting(SightingPhoto::share)
                .isEqualTo(share);

        repository().update(photo.withShare(null));
        assertThat(repository().getByName(photo.id())).get().extracting(SightingPhoto::share).isNull();
    }

    /** The fixture's third photo (egg laying) is submitted for the swallowtail it shows. */
    @Test
    default void getByName_aSubmittedFixturePhoto_readsItsShare() {
        assertThat(repository().getByName(TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id))
                .get().extracting(SightingPhoto::share)
                .isEqualTo(PhotoShare.submitted(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                        Instant.parse("2026-04-10T09:00:00Z")));
    }

    // =========================================================================
    // getByShareStatus
    // =========================================================================

    @Test
    default void getByShareStatus_nullArguments() {
        assertThatThrownBy(() -> repository().getByShareStatus(null, PageRequest.console(0)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("status");
        assertThatThrownBy(() -> repository().getByShareStatus(ShareStatus.SUBMITTED, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("request");
    }

    /** Only the photos with that status, across sightings and naturalists, oldest submitted first, then by id. */
    @Test
    default void getByShareStatus_oldestSubmittedFirst() {
        SightingPhoto later = newEntity().withShows(List.of(EcologyFixtureRefs.HONEY_BEE))
                .withShare(PhotoShare.submitted(EcologyFixtureRefs.HONEY_BEE, Instant.parse("2026-05-01T08:00:00Z")));
        SightingPhoto earliest = ghostEntity().withShows(List.of(EcologyFixtureRefs.HONEY_BEE))
                .withShare(PhotoShare.submitted(EcologyFixtureRefs.HONEY_BEE, Instant.parse("2026-03-01T08:00:00Z")));
        SightingPhoto returned = new SightingPhoto(SightingPhotoId.create(),
                TestEcologyIdentifiers.Sightings.SchoolVisitBee.id, Instant.parse("2026-05-02T18:10:00Z"),
                PhotoId.create(), List.of(EcologyFixtureRefs.HONEY_BEE),
                new PhotoShare(EcologyFixtureRefs.HONEY_BEE, ShareStatus.RETURNED, Instant.parse("2026-05-03T08:00:00Z"),
                        Instant.parse("2026-05-04T08:00:00Z"), "Blurred."));
        repository().insert(later);
        repository().insert(earliest);
        repository().insert(returned);

        Page<SightingPhoto> submitted = repository().getByShareStatus(ShareStatus.SUBMITTED, PageRequest.console(0));

        assertThat(submitted.content()).extracting(SightingPhoto::id).containsExactly(
                earliest.id(), TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id, later.id());
        assertThat(repository().getByShareStatus(ShareStatus.RETURNED, PageRequest.console(0)).content())
                .extracting(SightingPhoto::id).containsExactly(returned.id());
        assertThat(repository().getByShareStatus(ShareStatus.SHARED, PageRequest.console(0)).content()).isEmpty();
    }

    /** A page holds at most its size and says another page follows. */
    @Test
    default void getByShareStatus_pages() {
        SightingPhoto later = newEntity().withShows(List.of(EcologyFixtureRefs.HONEY_BEE))
                .withShare(PhotoShare.submitted(EcologyFixtureRefs.HONEY_BEE, Instant.parse("2026-05-01T08:00:00Z")));
        repository().insert(later);

        Page<SightingPhoto> first = repository().getByShareStatus(ShareStatus.SUBMITTED, PageRequest.of(0, 1));
        Page<SightingPhoto> second = repository().getByShareStatus(ShareStatus.SUBMITTED, PageRequest.of(1, 1));

        assertThat(first.content()).extracting(SightingPhoto::id)
                .containsExactly(TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id);
        assertThat(first.hasNext()).isTrue();
        assertThat(second.content()).extracting(SightingPhoto::id).containsExactly(later.id());
        assertThat(second.hasNext()).isFalse();
    }

    // =========================================================================
    // foreign key
    // =========================================================================

    @Test
    default void insert_photoOfAnUnknownSighting_throwsForeignKeyConstraintException() {
        SightingPhoto orphan = new SightingPhoto(
                SightingPhotoId.create(),
                TestEcologyIdentifiers.NotFound.sighting,
                Instant.parse("2026-04-06T20:35:00Z"),
                PhotoId.create(),
                List.of(),
                null);

        assertThatThrownBy(() -> repository().insert(orphan))
                .isInstanceOf(ForeignKeyConstraintException.class);
    }

    // =========================================================================
    // getBySightings
    // =========================================================================

    @Test
    default void getBySightings_nullSightings() {
        assertThatThrownBy(() -> repository().getBySightings(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("sightings");
    }

    @Test
    default void getBySightings_noSightings_returnsEmpty() {
        assertThat(repository().getBySightings(Set.of())).isEmpty();
    }

    @Test
    default void getBySightings_sightingWithNoPhotos_returnsEmpty() {
        assertThat(repository().getBySightings(Set.of(TestEcologyIdentifiers.Sightings.BeeOnBorage.id))).isEmpty();
        assertThat(repository().getBySightings(Set.of(TestEcologyIdentifiers.NotFound.sighting))).isEmpty();
    }

    @Test
    default void getBySightings_returnsThePhotosOfThatSighting() {
        List<SightingPhoto> result = repository().getBySightings(
                Set.of(TestEcologyIdentifiers.Sightings.PipevineLarvae.id));

        assertThat(result).extracting(SightingPhoto::id).containsExactlyInAnyOrder(
                TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id,
                TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.Second.id);
        assertThat(result).extracting(SightingPhoto::sightingId)
                .containsOnly(TestEcologyIdentifiers.Sightings.PipevineLarvae.id);
    }

    /** Two sightings and an unknown one, one read: each known sighting contributes its own photos. */
    @Test
    default void getBySightings_severalSightings_returnsThePhotosOfEach() {
        Set<SightingId> sightings = Set.of(
                TestEcologyIdentifiers.Sightings.PipevineLarvae.id,
                TestEcologyIdentifiers.Sightings.EggLaying.id,
                TestEcologyIdentifiers.NotFound.sighting);

        assertThat(repository().getBySightings(sightings)).hasSize(4);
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
    default void delete_knownId_removesOnlyThatPhoto() {
        repository().delete(TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id);

        assertThat(repository().getByName(TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id)).isEmpty();
        assertThat(repository().getByName(TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.Second.id)).isPresent();
    }

    // =========================================================================
    // deleteBySighting
    // =========================================================================

    @Test
    default void deleteBySighting_nullSighting() {
        assertThatThrownBy(() -> repository().deleteBySighting(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("sighting");
    }

    @Test
    default void deleteBySighting_sightingWithNoPhotos_isANoOp() {
        long before = source().entityStream().count();

        assertThatCode(() -> repository().deleteBySighting(TestEcologyIdentifiers.Sightings.BeeOnBorage.id))
                .doesNotThrowAnyException();

        assertThat(source().entityStream().count()).isEqualTo(before);
    }

    @Test
    default void deleteBySighting_removesEveryPhotoOfThatSightingOnly() {
        repository().deleteBySighting(TestEcologyIdentifiers.Sightings.PipevineLarvae.id);

        assertThat(repository().getBySightings(Set.of(TestEcologyIdentifiers.Sightings.PipevineLarvae.id))).isEmpty();
        assertThat(repository().getBySightings(Set.of(TestEcologyIdentifiers.Sightings.EggLaying.id))).hasSize(2);
    }
}
