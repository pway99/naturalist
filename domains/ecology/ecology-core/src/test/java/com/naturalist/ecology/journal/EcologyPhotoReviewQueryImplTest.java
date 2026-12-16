package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.Identification;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.photos.PhotoId;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.TestDirectories;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EcologyPhotoReviewQueryImplTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final NaturalistName DELIA = TestEcologyIdentifiers.Naturalists.Delia.name;
    private static final SightingPhotoId FIXTURE_SUBMITTED = TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake
    Catalog catalog = EcologyTestCatalog.create();
    @Fake
    ImageStore imageStore = new FilesystemImageStore(newImageRoot(), Resilience.noOp());
    @Wired
    PhotoReviewQuery reviews;
    @Wired
    PhotoReviewCommand reviewCommand;
    @Wired
    JournalCommand.SightingCommand sightingCommand;
    @Wired
    JournalRepository.SightingRepository sightings;
    @Wired
    JournalRepository.SightingPhotoRepository photos;

    @Test
    void pending_oldestFirst_acrossNaturalists() {
        SightingPhoto deliasLater = submitted(TestEcologyIdentifiers.Sightings.SchoolVisitBee.id,
                Instant.parse("2026-05-03T08:00:00Z"));
        SightingPhoto patricksEarlier = submitted(TestEcologyIdentifiers.Sightings.BeeOnBorage.id,
                Instant.parse("2026-04-07T08:00:00Z"));

        Page<PhotoReview> pending = reviews.pending(PageRequest.console(0));

        assertThat(pending.content()).extracting(PhotoReview::id)
                .containsExactly(patricksEarlier.id(), FIXTURE_SUBMITTED, deliasLater.id());
        assertThat(pending.content()).extracting(PhotoReview::naturalist).containsExactly(PATRICK, PATRICK, DELIA);
        PhotoReview first = pending.content().getFirst();
        assertThat(first.photo()).isEqualTo(patricksEarlier.photo());
        assertThat(first.subject()).isEqualTo(EcologyFixtureRefs.HONEY_BEE);
        assertThat(first.submittedOn()).isEqualTo(Instant.parse("2026-04-07T08:00:00Z"));
        assertThat(first.identification()).isNull();
    }

    @Test
    void pending_carriesTheSightingsIdentification() {
        Identification identification = new Identification(0.82, "Black wings with blue iridescence.", List.of());
        Sighting identified = new Sighting(SightingId.create(), DELIA,
                List.of(new Participant(EcologyFixtureRefs.HONEY_BEE, null, null)), List.of(),
                Instant.parse("2026-06-01T10:00:00Z"), null, null, null, "By the fence.", identification);
        sightings.insert(identified);
        SightingPhoto photo = submitted(identified.id(), Instant.parse("2026-06-02T08:00:00Z"));

        assertThat(reviews.pending(photo.id())).get().extracting(PhotoReview::identification)
                .isEqualTo(identification);
    }

    @Test
    void pending_deletedSighting_leavesTheQueue() {
        sightingCommand.delete(PATRICK, TestEcologyIdentifiers.Sightings.EggLaying.id);

        assertThat(reviews.pending(PageRequest.console(0)).content()).isEmpty();
        assertThat(reviews.pending(FIXTURE_SUBMITTED)).isEmpty();
    }

    @Test
    void pending_aDecidedOrPrivatePhoto_isNotPending() {
        assertThat(reviews.pending(FIXTURE_SUBMITTED)).isPresent();
        assertThat(reviews.pending(TestEcologyIdentifiers.Sightings.EggLaying.Photos.Fourth.id)).isEmpty();
        assertThat(reviews.pending(TestEcologyIdentifiers.NotFound.photo)).isEmpty();

        reviewCommand.returnWithNote(FIXTURE_SUBMITTED, "The wings are cut off.");

        assertThat(reviews.pending(FIXTURE_SUBMITTED)).isEmpty();
        assertThat(reviews.pending(PageRequest.console(0)).content()).isEmpty();
    }

    /** A honey-bee photo of {@code sighting}, submitted at {@code on}. */
    private SightingPhoto submitted(SightingId sighting, Instant on) {
        SightingPhoto photo = new SightingPhoto(SightingPhotoId.create(), sighting, on.minusSeconds(60),
                PhotoId.create(), List.of(EcologyFixtureRefs.HONEY_BEE),
                PhotoShare.submitted(EcologyFixtureRefs.HONEY_BEE, on));
        photos.insert(photo);
        return photo;
    }

    private static Path newImageRoot() {
        try {
            return TestDirectories.create("ecology-review-images");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
