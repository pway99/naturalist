package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoQuery;
import com.naturalist.photos.Visibility;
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
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologyPhotoReviewCommandImplTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final SightingPhotoId SUBMITTED = TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id;
    private static final SightingPhotoId PRIVATE = TestEcologyIdentifiers.Sightings.EggLaying.Photos.Fourth.id;
    /** When Patrick saw the egg laying the fixture photo is of. */
    private static final Instant EGG_LAYING_OBSERVED = Instant.parse("2026-04-09T21:00:00Z");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake
    Catalog catalog = EcologyTestCatalog.create();
    @Fake
    ImageStore imageStore = new FilesystemImageStore(newImageRoot(), Resilience.noOp());
    @Wired
    PhotoReviewCommand command;
    @Wired
    EcologyRecordingSharedPhotoReceivers receivers;
    @Wired
    JournalQuery query;
    @Wired
    JournalRepository.SightingPhotoRepository photos;
    @Wired
    PhotoQuery photoQuery;

    @Test
    void approve_sharesThePhotoWithItsDomain_publishesIt_andMarksItShared() {
        SightingPhoto before = query.photos().getByName(SUBMITTED).orElseThrow();

        command.approve(SUBMITTED);

        assertThat(receivers.shared()).containsExactly(new EcologyRecordingSharedPhotoReceivers.Shared(
                EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, before.photo(), PATRICK, EGG_LAYING_OBSERVED));
        assertThat(photoQuery.byId(before.photo())).get().extracting(Photo::visibility).isEqualTo(Visibility.PUBLIC);
        PhotoShare share = query.photos().getByName(SUBMITTED).orElseThrow().share();
        assertThat(share.status()).isEqualTo(ShareStatus.SHARED);
        assertThat(share.subject()).isEqualTo(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL);
        assertThat(share.submittedOn()).isEqualTo(before.share().submittedOn());
        assertThat(share.reviewedOn()).isNotNull();
        assertThat(share.note()).isNull();
    }

    @Test
    void approve_notSubmitted_refused() {
        assertThatThrownBy(() -> command.approve(PRIVATE)).isInstanceOf(InvariantViolationException.class);
        command.approve(SUBMITTED);
        assertThatThrownBy(() -> command.approve(SUBMITTED)).isInstanceOf(InvariantViolationException.class);

        assertThat(receivers.shared()).hasSize(1);
        assertThat(nte.counts().violations("EcologyPhotoReviewCommandImpl.approve.submitted")).hasSize(2);
        assertThat(query.photos().getByName(PRIVATE).orElseThrow().share()).isNull();
    }

    @Test
    void approve_unknownPhoto_isNotFound() {
        assertThatThrownBy(() -> command.approve(TestEcologyIdentifiers.NotFound.photo))
                .isInstanceOf(EntryNotFoundException.class);
        assertThat(receivers.shared()).isEmpty();
    }

    /** The photo store refuses to publish a photo it does not hold: counted, rethrown, and the share stays submitted. */
    @Test
    void approve_failsAfterTheReceiver_staysSubmitted() {
        SightingPhoto unstored = new SightingPhoto(SightingPhotoId.create(),
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id, Instant.parse("2026-04-06T20:40:00Z"),
                PhotoId.create(), List.of(EcologyFixtureRefs.HONEY_BEE),
                PhotoShare.submitted(EcologyFixtureRefs.HONEY_BEE, Instant.parse("2026-04-07T08:00:00Z")));
        photos.insert(unstored);

        assertThatThrownBy(() -> command.approve(unstored.id())).isInstanceOf(RuntimeException.class);

        assertThat(receivers.shared()).hasSize(1);
        assertThat(query.photos().getByName(unstored.id()).orElseThrow().share().status())
                .isEqualTo(ShareStatus.SUBMITTED);
        assertThat(nte.counts().violations("EcologyPhotoReviewCommandImpl.approve.photoPublish")).hasSize(1);
    }

    @Test
    void returnWithNote_noteShownToOwner() {
        SightingPhoto before = query.photos().getByName(SUBMITTED).orElseThrow();

        command.returnWithNote(SUBMITTED, "The eggs are out of focus.");

        SightingPhoto owners = query.photos().forSightings(Set.of(before.sightingId())).stream()
                .filter(photo -> photo.id().equals(SUBMITTED)).findFirst().orElseThrow();
        assertThat(owners.share().status()).isEqualTo(ShareStatus.RETURNED);
        assertThat(owners.share().note()).isEqualTo("The eggs are out of focus.");
        assertThat(owners.share().reviewedOn()).isNotNull();
        assertThat(receivers.shared()).isEmpty();
        assertThat(photoQuery.byId(before.photo())).get().extracting(Photo::visibility)
                .isEqualTo(Visibility.PRIVATE);
    }

    @Test
    void returnWithNote_blankNote_refused() {
        assertThatThrownBy(() -> command.returnWithNote(SUBMITTED, "  "))
                .isInstanceOf(InvariantViolationException.class);
        assertThat(query.photos().getByName(SUBMITTED).orElseThrow().share().status())
                .isEqualTo(ShareStatus.SUBMITTED);
    }

    @Test
    void returnWithNote_notSubmitted_refused() {
        assertThatThrownBy(() -> command.returnWithNote(PRIVATE, "No."))
                .isInstanceOf(InvariantViolationException.class);
        assertThat(nte.counts().violations("EcologyPhotoReviewCommandImpl.returnWithNote.submitted")).hasSize(1);
    }

    private static Path newImageRoot() {
        try {
            return TestDirectories.create("ecology-review-command");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
