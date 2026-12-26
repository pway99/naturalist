package com.naturalist.ecology.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.EcologySightingTestEntitySource;
import com.naturalist.ecology.journal.JournalCommand;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.PhotoShare;
import com.naturalist.ecology.journal.ShareStatus;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.Identification;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The review queue's admin pages as a security-free {@code @WebMvcTest} slice ({@link JournalControllerTestConfig}):
 * the app's security admits only the admin to {@code /admin/**}, which the app's own test proves. The fixture's one
 * submitted photo is Patrick's swallowtail laying eggs.
 */
@WebMvcTest
class PhotoReviewControllerWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = JournalControllerTestConfig.DATABASE;

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final SightingPhotoId SUBMITTED = TestEcologyIdentifiers.Sightings.EggLaying.Photos.Third.id;
    private static final String SUBMITTED_ID = NamedValues.value(SUBMITTED).toString();
    private static final String PRIVATE_ID =
            NamedValues.value(TestEcologyIdentifiers.Sightings.EggLaying.Photos.Fourth.id).toString();
    private static final String CSRF_PARAM = "naturalistCsrfParam";
    private static final String CSRF_TOKEN = "naturalistCsrfToken";

    @Autowired
    MockMvc mockMvc;

    @Test
    void photoReviews_listsTheSubmittedPhoto_withSearchLinksAndForms_andNoPlaceOrNotes() throws Exception {
        mockMvc.perform(get("/admin/photo-reviews")
                .requestAttr(CSRF_PARAM, "_csrf").requestAttr(CSRF_TOKEN, "token-123"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Photo reviews")))
                .andExpect(content().string(containsString("battus philenor")))
                .andExpect(content().string(containsString("patrick-way")))
                .andExpect(content().string(containsString("/admin/photo-reviews/" + SUBMITTED_ID + "/image")))
                .andExpect(content().string(containsString("https://eol.org/search?q=battus+philenor")))
                .andExpect(content().string(containsString("https://www.inaturalist.org/search?q=battus+philenor")))
                .andExpect(content().string(containsString(
                        "https://bugguide.net/index.php?q=search&amp;keys=battus+philenor")))
                .andExpect(content().string(containsString(
                        "action=\"/admin/photo-reviews/" + SUBMITTED_ID + "/approve\"")))
                .andExpect(content().string(containsString(
                        "action=\"/admin/photo-reviews/" + SUBMITTED_ID + "/return\"")))
                .andExpect(content().string(containsString("value=\"token-123\"")))
                .andExpect(content().string(not(containsString("Synthetic test entry"))))
                .andExpect(content().string(not(containsString("/photos/"))));
    }

    @Test
    void photoReviews_plantSubject_hasNoBugGuideLink_andShowsTheIdentification() throws Exception {
        Identification identification = new Identification(0.82, "Blue star-shaped flowers, hairy stems.", List.of());
        Sighting identified = new Sighting(SightingId.create(), PATRICK,
                List.of(new Participant(JournalControllerTestConfig.BORAGE, null, null)), List.of(),
                Instant.parse("2026-06-01T10:00:00Z"), null, null, null, "Behind the shed.", identification);
        database.getNamed(EcologySightingTestEntitySource.class).insert(identified);
        JournalCommand.PhotoCommand photos = JournalControllerTestConfig.ECOLOGY.journalCommand().photos();
        SightingPhotoId photo = photos.add(PATRICK, identified.id(), ImageUpload.of(ImageFixtures.decodableJpeg()));
        photos.submit(PATRICK, photo, JournalControllerTestConfig.BORAGE);
        JournalControllerTestConfig.ECOLOGY.photoReviewCommand().returnWithNote(SUBMITTED, "Out of focus.");

        mockMvc.perform(get("/admin/photo-reviews"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("borago officinalis")))
                .andExpect(content().string(containsString("Blue star-shaped flowers, hairy stems.")))
                .andExpect(content().string(containsString("82%")))
                .andExpect(content().string(containsString("https://eol.org/search?q=borago+officinalis")))
                .andExpect(content().string(not(containsString("bugguide"))))
                .andExpect(content().string(not(containsString("Behind the shed."))));
    }

    @Test
    void photoReviews_emptyQueue_saysSo() throws Exception {
        JournalControllerTestConfig.ECOLOGY.photoReviewCommand().returnWithNote(SUBMITTED, "Out of focus.");

        mockMvc.perform(get("/admin/photo-reviews"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No photos are waiting for review.")));
    }

    @Test
    void approve_sharesThePhoto_andRedirectsWithANotice() throws Exception {
        int before = JournalControllerTestConfig.ECOLOGY.sharedPhotoReceivers().shared().size();

        mockMvc.perform(post("/admin/photo-reviews/" + SUBMITTED_ID + "/approve"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/photo-reviews"))
                .andExpect(flash().attribute("notice", "Shared on the page of battus philenor."));

        assertThat(JournalControllerTestConfig.ECOLOGY.sharedPhotoReceivers().shared()).hasSize(before + 1);
        assertThat(share(SUBMITTED)).isEqualTo(ShareStatus.SHARED);
    }

    @Test
    void approve_notWaiting_redirectsWithANotice_andSharesNothing() throws Exception {
        int before = JournalControllerTestConfig.ECOLOGY.sharedPhotoReceivers().shared().size();

        mockMvc.perform(post("/admin/photo-reviews/" + PRIVATE_ID + "/approve"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/photo-reviews"))
                .andExpect(flash().attribute("notice", "That photo could not be shared: it is no longer waiting for"
                        + " review, or its organism's page refused it."));

        assertThat(JournalControllerTestConfig.ECOLOGY.sharedPhotoReceivers().shared()).hasSize(before);

        assertThat(counts.violations("PhotoReviewController.approve.approvalAccepted")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void return_withANote_returnsThePhoto() throws Exception {
        mockMvc.perform(post("/admin/photo-reviews/" + SUBMITTED_ID + "/return").param("note", "Out of focus."))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/photo-reviews"))
                .andExpect(flash().attribute("notice", "Returned to patrick-way with your note."));

        assertThat(share(SUBMITTED)).isEqualTo(ShareStatus.RETURNED);
    }

    @Test
    void return_withoutANote_isRefused_andChangesNothing() throws Exception {
        mockMvc.perform(post("/admin/photo-reviews/" + SUBMITTED_ID + "/return").param("note", " "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/photo-reviews"))
                .andExpect(flash().attribute("notice", "A returned photo needs a note for the naturalist."));

        assertThat(share(SUBMITTED)).isEqualTo(ShareStatus.SUBMITTED);
    }

    @Test
    void return_withANoteOverTheLimit_isRefusedAtTheEdge_andChangesNothing() throws Exception {
        mockMvc.perform(post("/admin/photo-reviews/" + SUBMITTED_ID + "/return")
                .param("note", "x".repeat(PhotoShare.MAX_NOTE_LENGTH + 1)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/photo-reviews"))
                .andExpect(flash().attribute("notice", "A note can be at most 2000 characters."));

        assertThat(counts.violations("PhotoReviewController.returnWithNote.note")).hasSize(1);
        assertThat(share(SUBMITTED)).isEqualTo(ShareStatus.SUBMITTED);
    }

    @Test
    void image_ofAWaitingPhoto_isServedPrivatelyAndUncached() throws Exception {
        SightingId bees = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;
        JournalCommand.PhotoCommand photos = JournalControllerTestConfig.ECOLOGY.journalCommand().photos();
        SightingPhotoId photo = photos.add(PATRICK, bees, ImageUpload.of(ImageFixtures.decodableJpeg()));
        photos.tag(PATRICK, bees, photo, List.of(JournalControllerTestConfig.HONEY_BEE));
        photos.submit(PATRICK, photo, JournalControllerTestConfig.HONEY_BEE);

        mockMvc.perform(get("/admin/photo-reviews/" + NamedValues.value(photo) + "/image"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().string("Cache-Control", containsString("private")));
    }

    @Test
    void image_ofAPhotoNotWaiting_isNotFound() throws Exception {
        mockMvc.perform(get("/admin/photo-reviews/" + PRIVATE_ID + "/image"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/admin/photo-reviews/not-an-id/image"))
                .andExpect(status().isNotFound());
    }

    private static ShareStatus share(SightingPhotoId id) {
        SightingPhoto photo = JournalControllerTestConfig.ECOLOGY.journalQuery().photos().getByName(id).orElseThrow();
        return photo.share() == null ? null : photo.share().status();
    }
}
