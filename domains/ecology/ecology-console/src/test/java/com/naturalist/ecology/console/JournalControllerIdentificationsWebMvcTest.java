package com.naturalist.ecology.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.EcologyPendingIdentificationTestEntitySource;
import com.naturalist.ecology.journal.IdentifyRow;
import com.naturalist.ecology.journal.PendingIdentification;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.test.ImageFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * What the naturalist sees of an identification request once submitted: the notice on {@code /journal}, the pending
 * rows above the timeline, the request page with Try again and Discard, and the request's photo tile. Patrick owns the
 * waiting, not-kept and failed fixtures; Delia's waiting one is never his to see.
 */
@WebMvcTest
class JournalControllerIdentificationsWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = JournalControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";
    private static final String HAS_VISION = "naturalist.hasVision";
    private static final String PATRICK = "patrick-way";
    private static final String NOTICE =
            "Submitted. Your photo is being identified — check back in a minute; it will appear in your journal.";
    private static final String CAP = "You have 3 identifications in progress — check back when one finishes.";
    private static final String WAITING_ROW = "Identifying 'the larva on the pipevine' — check back soon";
    private static final String NOT_KEPT_ROW = "the bee on the borage: not found";
    private static final String FAILED_ROW = "the spider on the fence: could not be identified (it took too long)";

    @Autowired
    MockMvc mockMvc;

    @Test
    void identifyRedirectsToJournalWithSubmittedNotice() throws Exception {
        mockMvc.perform(multipart("/journal/sightings/new")
                .file(new MockMultipartFile("identifyPhoto", "bee.jpg", "image/jpeg",
                        ImageFixtures.decodableJpeg()))
                .param("identifyTarget", "the bee")
                .param("observedOn", "2026-05-03T10:00")
                .param("participantMode", "identify").param("participantRef", "")
                .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andExpect(redirectedUrl("/journal"))
                .andExpect(flash().attribute("submitted", true));

        String page = journal(true);
        String plain = journal(false);

        assertThat(page).contains(NOTICE);
        assertThat(plain).doesNotContain("Submitted. Your photo");
    }

    @Test
    void journalListsPendingAboveTimeline() throws Exception {
        String page = journal(false);

        assertThat(page).contains(WAITING_ROW).contains(NOT_KEPT_ROW).contains(FAILED_ROW)
                .doesNotContain("the bee at the box");
        // newest submitted first: the failed one (9 Apr), the not-kept one (8 Apr), the waiting one (7 Apr)
        assertThat(page.indexOf(FAILED_ROW)).isLessThan(page.indexOf(NOT_KEPT_ROW));
        assertThat(page.indexOf(NOT_KEPT_ROW)).isLessThan(page.indexOf(WAITING_ROW));
        // above the timeline's first row
        assertThat(page.indexOf(WAITING_ROW)).isLessThan(page.indexOf("class=\"journal-row\""));
        assertThat(page).contains("href=\"/journal/identifications/" + id(TestEcologyIdentifiers
                .PendingIdentifications.NotKept.id) + "\"");
    }

    @Test
    void requestPageShowsModelWordsAndTryAgain() throws Exception {
        String notKept = id(TestEcologyIdentifiers.PendingIdentifications.NotKept.id);

        String page = mockMvc.perform(get("/journal/identifications/" + notKept)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("We couldn't find the bee on the borage in this photo.")
                .contains("honey bee").contains("Apis mellifera")
                .contains("Synthetic test entry: the striped abdomen.")
                .contains("src=\"/journal/identifications/" + notKept + "/tile\"")
                .contains("action=\"/journal/identifications/" + notKept + "/retry\"")
                .contains("name=\"target\"").contains("value=\"the bee on the borage\"")
                .contains("Try again")
                .contains("action=\"/journal/identifications/" + notKept + "/discard\"")
                .as("another photo is offered, not required, while the stored one is kept")
                .contains("<input type=\"file\" name=\"photo\" accept=\"image/*\">");
    }

    @Test
    void requestPage_failed_wordsTheReason() throws Exception {
        String page = mockMvc.perform(get("/journal/identifications/"
                + id(TestEcologyIdentifiers.PendingIdentifications.Failed.id))
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("The identifier took too long to answer.").contains("Try again");
    }

    @Test
    void requestPage_waiting_offersNoTryAgain() throws Exception {
        String page = mockMvc.perform(get("/journal/identifications/"
                + id(TestEcologyIdentifiers.PendingIdentifications.Waiting.id))
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains(WAITING_ROW).doesNotContain("/retry").contains("/discard");
    }

    @Test
    void requestPage_rateLimited_saysTooManyRequests() throws Exception {
        String page = mockMvc.perform(get("/journal/identifications/"
                + id(TestEcologyIdentifiers.PendingIdentifications.NotKept.id)).param("limit", "RATE")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("Too many identification requests right now.");
        assertThat(database.counts().violations("JournalController.identification.limit")).isEmpty();
    }

    @Test
    void requestPage_unknownLimit_isCountedAndShowsNoNotice() throws Exception {
        String page = mockMvc.perform(get("/journal/identifications/"
                + id(TestEcologyIdentifiers.PendingIdentifications.NotKept.id)).param("limit", "DAILY")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(page).doesNotContain("Too many identification requests right now.");
        assertThat(database.counts().violations("JournalController.identification.limit")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void retryRedirectsWithSubmittedNotice() throws Exception {
        PendingIdentificationId notKept = TestEcologyIdentifiers.PendingIdentifications.NotKept.id;

        mockMvc.perform(multipart("/journal/identifications/" + id(notKept) + "/retry")
                .param("target", "the striped bee")
                .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andExpect(redirectedUrl("/journal"))
                .andExpect(flash().attribute("submitted", true));

        PendingIdentification retried = mine(notKept).orElseThrow();
        assertThat(retried.waiting()).isTrue();
        assertThat(retried.target()).isEqualTo("the striped bee");
    }

    @Test
    void retry_blankTarget_showsThePageAgain() throws Exception {
        PendingIdentificationId notKept = TestEcologyIdentifiers.PendingIdentifications.NotKept.id;

        mockMvc.perform(multipart("/journal/identifications/" + id(notKept) + "/retry")
                .param("target", " ")
                .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andExpect(redirectedUrl("/journal/identifications/" + id(notKept) + "?error=target"));

        assertThat(requestPage(notKept, "target")).contains("Say what to identify");
        assertThat(mine(notKept).orElseThrow().waiting()).isFalse();
    }

    @Test
    void retry_withoutVision_isRefusedUnqueued() throws Exception {
        PendingIdentificationId notKept = TestEcologyIdentifiers.PendingIdentifications.NotKept.id;

        mockMvc.perform(multipart("/journal/identifications/" + id(notKept) + "/retry")
                .param("target", "the striped bee")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(redirectedUrl("/journal/identifications/" + id(notKept) + "?error=vision"));

        assertThat(requestPage(notKept, "vision")).contains("Identifying from a photo needs identification access.");
        assertThat(mine(notKept).orElseThrow().waiting()).isFalse();
    }

    @Test
    void retry_photoUnusable_usesTheNewPhoto() throws Exception {
        PendingIdentification failed = mine(TestEcologyIdentifiers.PendingIdentifications.Failed.id).orElseThrow();
        PendingIdentificationId id = PendingIdentificationId.create();
        database.getNamed(EcologyPendingIdentificationTestEntitySource.class).insert(
                new PendingIdentification(id, failed.naturalist(), failed.searched(), failed.interactions(),
                        failed.observedOn(), failed.zone(), failed.subZone(), failed.area(), failed.notes(),
                        failed.target(), failed.count(), failed.stage(), failed.location(), failed.correcting(),
                        failed.photo(), failed.status(), Instant.parse("2026-04-10T08:00:00Z"), failed.attemptedAt(),
                        null, new PendingIdentification.Failure(
                                PendingIdentification.Failure.Reason.PHOTO_UNUSABLE, null, null)));

        String page = mockMvc.perform(get("/journal/identifications/" + id(id))
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(page).contains("The identifier could not read this photo. Try again with another photo.")
                .contains("<input type=\"file\" name=\"photo\" accept=\"image/*\">");

        mockMvc.perform(multipart("/journal/identifications/" + id(id) + "/retry")
                .file(new MockMultipartFile("photo", "bee.jpg", "image/jpeg", ImageFixtures.decodableJpeg()))
                .param("target", failed.target())
                .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andExpect(redirectedUrl("/journal"));

        PendingIdentification retried = mine(id).orElseThrow();
        assertThat(retried.waiting()).isTrue();
        assertThat(retried.photo()).isNotNull().isNotEqualTo(failed.photo());
        mockMvc.perform(get("/journal/identifications/" + id(id) + "/tile").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk());
    }

    @Test
    void retry_photoTheStoreRefuses_showsThePageWith422_unqueued() throws Exception {
        PendingIdentificationId notKept = TestEcologyIdentifiers.PendingIdentifications.NotKept.id;

        String page = mockMvc.perform(multipart("/journal/identifications/" + id(notKept) + "/retry")
                .file(new MockMultipartFile("photo", "notes.txt", "image/jpeg",
                        "not a photo".getBytes(StandardCharsets.US_ASCII)))
                .param("target", "the striped bee")
                .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andExpect(status().is(422))
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("That file is not a JPEG, PNG or WebP photo under 20 MB.")
                .contains("action=\"/journal/identifications/" + id(notKept) + "/retry\"");
        assertThat(mine(notKept).orElseThrow().waiting()).isFalse();
    }

    @Test
    void discardRedirectsToJournal() throws Exception {
        PendingIdentificationId failed = TestEcologyIdentifiers.PendingIdentifications.Failed.id;

        mockMvc.perform(post("/journal/identifications/" + id(failed) + "/discard")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(redirectedUrl("/journal"));

        assertThat(mine(failed)).isEmpty();
    }

    @Test
    void otherNaturalistsRequestIsNotFound() throws Exception {
        String delias = id(TestEcologyIdentifiers.PendingIdentifications.DeliaWaiting.id);

        mockMvc.perform(get("/journal/identifications/" + delias).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());
        mockMvc.perform(multipart("/journal/identifications/" + delias + "/retry").param("target", "a bee")
                .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/journal/identifications/" + delias + "/discard")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/journal/identifications/" + delias + "/tile").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/journal/identifications/not-an-id").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());

        assertThat(JournalControllerTestConfig.ECOLOGY.journalQuery().identifications()
                .forNaturalistAndId(NaturalistName.of("delia-durrell"),
                        TestEcologyIdentifiers.PendingIdentifications.DeliaWaiting.id)).isPresent();

        assertThat(database.counts().violations("JournalController.retryIdentification.entryFound")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
        assertThat(database.counts().violations("JournalController.discardIdentification.entryFound")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void tile_servesTheOwnersWaitingPhoto() throws Exception {
        PendingIdentificationId submitted = submit("a bee");

        mockMvc.perform(get("/journal/identifications/" + id(submitted) + "/tile")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"));
        mockMvc.perform(get("/journal/identifications/" + id(submitted) + "/tile")
                .requestAttr(CURRENT_NATURALIST, "delia-durrell"))
                .andExpect(status().isNotFound());
        assertThat(database.counts().violations("JournalController.identificationTile.photoPresent"))
                .as("another's request is a 404 at once, not a request without a photo").isEmpty();
    }

    @Test
    void retry_storeTimedOut_showsThePageBusy_unqueued() throws Exception {
        PendingIdentificationId notKept = TestEcologyIdentifiers.PendingIdentifications.NotKept.id;
        JournalControllerTestConfig.IMAGE_STORE.failStores(new IllegalStateException(
                "Timeout 'image.store.write' exceeded its configured duration", new TimeoutException()));
        try {
            mockMvc.perform(multipart("/journal/identifications/" + id(notKept) + "/retry")
                    .file(new MockMultipartFile("photo", "bee.jpg", "image/jpeg", ImageFixtures.decodableJpeg()))
                    .param("target", "the striped bee")
                    .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                    .andExpect(redirectedUrl("/journal/identifications/" + id(notKept) + "?error=busy"));
        } finally {
            JournalControllerTestConfig.IMAGE_STORE.recover();
        }

        assertThat(requestPage(notKept, "busy")).contains("The photo store is busy. Wait a moment and try again.");
        assertThat(mine(notKept).orElseThrow().waiting()).isFalse();
        assertThat(database.counts().violations("JournalController.retryIdentification.notBusy")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("warn"));
    }

    @Test
    void capRefusalShowsCopy() throws Exception {
        // Patrick's fixtures hold one waiting request: two more make three, and the retry is refused
        submit("a bee");
        submit("another bee");
        PendingIdentificationId notKept = TestEcologyIdentifiers.PendingIdentifications.NotKept.id;

        mockMvc.perform(multipart("/journal/identifications/" + id(notKept) + "/retry")
                .param("target", "the striped bee")
                .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andExpect(redirectedUrl("/journal/identifications/" + id(notKept) + "?error=waiting"));

        assertThat(requestPage(notKept, "waiting")).contains(CAP);
        assertThat(mine(notKept).orElseThrow().waiting()).isFalse();

        assertThat(database.counts().violations("JournalController.retryIdentification.pendingWithinLimit")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void revealsAddressAsksForANewPhoto() throws Exception {
        PendingIdentification fixture = mine(TestEcologyIdentifiers.PendingIdentifications.NotKept.id).orElseThrow();
        PendingIdentification revealing = fixture.withAnswer(new PendingIdentification.Answer(
                PendingIdentification.REVEALS_ADDRESS, null, null, null, "12 Garden Lane", null, null))
                .withPhoto(null);
        PendingIdentificationId id = PendingIdentificationId.create();
        database.getNamed(EcologyPendingIdentificationTestEntitySource.class).insert(
                new PendingIdentification(id, revealing.naturalist(), revealing.searched(), revealing.interactions(),
                        revealing.observedOn(), revealing.zone(), revealing.subZone(), revealing.area(),
                        revealing.notes(), revealing.target(), revealing.count(), revealing.stage(),
                        revealing.location(), revealing.correcting(), null, revealing.status(),
                        Instant.parse("2026-04-10T08:00:00Z"), revealing.attemptedAt(), revealing.answer(), null));

        String page = mockMvc.perform(get("/journal/identifications/" + id(id))
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(multipart("/journal/identifications/" + id(id) + "/retry")
                .param("target", "the bee").requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andExpect(redirectedUrl("/journal/identifications/" + id(id) + "?error=photo"));
        String withoutPhoto = requestPage(id, "photo");

        mockMvc.perform(get("/journal/identifications/" + id(id) + "/tile").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());
        assertThat(database.counts().violations("JournalController.identificationTile.photoPresent")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
        assertThat(page).contains("Your photo shows 12 Garden Lane.")
                .contains("type=\"file\" name=\"photo\"").contains("required")
                .doesNotContain("/tile\"");
        assertThat(withoutPhoto).contains("Choose a new photo");

        mockMvc.perform(multipart("/journal/identifications/" + id(id) + "/retry")
                .file(new MockMultipartFile("photo", "bee.jpg", "image/jpeg", ImageFixtures.decodableJpeg()))
                .param("target", "the bee").requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andExpect(redirectedUrl("/journal"));
        assertThat(mine(id).orElseThrow().photo()).isNotNull();
    }

    private String requestPage(PendingIdentificationId request, String error) throws Exception {
        return mockMvc.perform(get("/journal/identifications/" + id(request)).param("error", error)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String journal(boolean submitted) throws Exception {
        return mockMvc.perform(get("/journal").flashAttr("submitted", submitted)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private static PendingIdentificationId submit(String target) {
        return JournalControllerTestConfig.ECOLOGY.journalCommand().sightings().recordIdentified(
                NaturalistName.of(PATRICK), List.of(), List.of(), Instant.parse("2026-05-03T10:00:00Z"), null, null,
                null, null, IdentifyRow.of(ImageUpload.of(ImageFixtures.decodableJpeg()), target, null, null));
    }

    private static Optional<PendingIdentification> mine(PendingIdentificationId id) {
        return JournalControllerTestConfig.ECOLOGY.journalQuery().identifications()
                .forNaturalistAndId(NaturalistName.of(PATRICK), id);
    }

    private static String id(PendingIdentificationId id) {
        return NamedValues.value(id).toString();
    }
}
