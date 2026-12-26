package com.naturalist.ecology.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.EcologyScriptedIdentificationCommand;
import com.naturalist.ecology.journal.IdentifyRow;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.PendingIdentification;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.BulkheadFullException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The sighting form's per-row toggle between searching the catalogue and identifying from a photo, as a
 * {@code @WebMvcTest} slice. A save with an identify row submits a request and asks no model: the ecology test
 * context's scripted identification counts calls, and stays at none.
 */
@WebMvcTest
class JournalControllerIdentifyTest {

    @RegisterExtension
    static final NaturalistTestExtension database = JournalControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";
    private static final String HAS_VISION = "naturalist.hasVision";
    private static final String PATRICK = "patrick-way";
    private static final String HONEY_BEE = "insects|SPECIES|apis-mellifera";
    private static final String BORAGE = "plants|SPECIES|borago-officinalis";
    private static final String BEE_ON_BORAGE = NamedValues.value(TestEcologyIdentifiers.Sightings.BeeOnBorage.id)
            .toString();
    private static final String TOGGLE = "Identify from a photo";
    private static final String STORE_BUSY = "The photo store is busy. Wait a moment and try again.";

    @Autowired
    MockMvc mockMvc;

    private final EcologyScriptedIdentificationCommand identification =
            JournalControllerTestConfig.ECOLOGY.identificationCommand();

    @Test
    void newSighting_withVision_showsToggle() throws Exception {
        String html = mockMvc.perform(get("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .requestAttr(HAS_VISION, true))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains(TOGGLE).contains(">Search<").contains("name=\"identifyPhoto\"")
                .contains("name=\"identifyTarget\"").contains("name=\"participantMode\" value=\"search\"");
    }

    @Test
    void newSighting_limitRate_saysTooManyRequests() throws Exception {
        String limited = mockMvc.perform(get("/journal/sightings/new").param("limit", "RATE")
                .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String other = mockMvc.perform(get("/journal/sightings/new").param("limit", "nonsense")
                .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andReturn().getResponse().getContentAsString();

        assertThat(limited).contains("Too many identification requests right now.");
        assertThat(other).doesNotContain("Too many identification requests");
    }

    @Test
    void newSighting_withoutVision_noToggle() throws Exception {
        String html = mockMvc.perform(get("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).doesNotContain(TOGGLE).doesNotContain("identifyPhoto").doesNotContain("identifyTarget");
    }

    @Test
    void newSighting_organismParam_prefillsRow() throws Exception {
        String html = mockMvc.perform(get("/journal/sightings/new").param("organism", HONEY_BEE)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("value=\"" + HONEY_BEE + "\"").contains("value=\"apis mellifera\"");
    }

    @Test
    void recordSighting_identifyRow_submitsAndRedirectsToTheJournal() throws Exception {
        int before = identification.calls();
        int sightings = sightingCount();

        mockMvc.perform(identifyingNewSighting(true)
                .param("participantMode", "search").param("participantRef", BORAGE)
                .param("participantCount", "").param("participantStage", "")
                .param("participantMode", "identify").param("participantRef", "")
                .param("participantCount", "2").param("participantStage", "adult"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/journal"))
                .andExpect(flash().attribute("submitted", true));

        assertThat(identification.calls()).as("the model is asked later, off the request").isEqualTo(before);
        assertThat(sightingCount()).isEqualTo(sightings);
        assertThat(waiting()).anySatisfy(request -> {
            assertThat(request.target()).isEqualTo("the bee on the borage");
            assertThat(request.count()).isEqualTo(2);
            assertThat(request.stage()).isEqualTo("adult");
            assertThat(request.notes()).isEqualTo("on the borage, mid-morning");
            assertThat(request.searched()).extracting(Participant::subject)
                    .containsExactly(JournalControllerTestConfig.BORAGE);
        });
    }

    @Test
    void recordSighting_identifyRowWithOtherPhotos_refusedWithoutSubmit() throws Exception {
        long requests = waiting().size();

        String html = mockMvc.perform(identifyingNewSighting(true)
                .file(new MockMultipartFile("photos", "more.jpg", "image/jpeg", ImageFixtures.decodableJpeg()))
                .param("participantMode", "identify").param("participantRef", ""))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("Add other photos once the identification has finished");
        assertThat(waiting()).hasSize((int) requests);
    }

    /**
     * The refusal above is the backstop: a form with an identifying row turns its other-photos field off and says
     * why, so the browser never sends the pair. A search-only form keeps the field on.
     */
    @Test
    void sightingForm_identifyingRow_turnsOtherPhotosOff() throws Exception {
        String identifying = mockMvc.perform(identifyingNewSighting(true)
                .file(new MockMultipartFile("photos", "more.jpg", "image/jpeg", ImageFixtures.decodableJpeg()))
                .param("participantMode", "identify").param("participantRef", ""))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();
        String searching = mockMvc.perform(get("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .requestAttr(HAS_VISION, true))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(identifying).contains("name=\"photos\" accept=\"image/*\" multiple class=\"journal-other-photos\" disabled")
                .containsPattern("<p class=\"journal-thin journal-other-photos-note\">\\s*Add other photos once");
        assertThat(searching).contains("name=\"photos\" accept=\"image/*\" multiple class=\"journal-other-photos\">")
                .contains("<p class=\"journal-thin journal-other-photos-note\" hidden>");
    }

    @Test
    void recordSighting_identifyRowWithoutVision_refusedWithoutCall() throws Exception {
        int before = identification.calls();
        int sightings = sightingCount();

        String html = mockMvc.perform(identifyingNewSighting(false)
                .param("participantMode", "identify").param("participantRef", ""))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(identification.calls()).isEqualTo(before);
        assertThat(sightingCount()).isEqualTo(sightings);
        assertThat(html).contains("Identifying from a photo needs identification access.");
    }

    @Test
    void recordSighting_twoIdentifyRows_refused() throws Exception {
        int before = identification.calls();

        String html = mockMvc.perform(identifyingNewSighting(true)
                .param("participantMode", "identify").param("participantRef", "")
                .param("participantMode", "identify").param("participantRef", ""))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(identification.calls()).isEqualTo(before);
        assertThat(html).contains("Identify one organism per save. Add the others by editing the sighting.");
    }

    @Test
    void recordSighting_threeWaiting_formAgain() throws Exception {
        // Patrick's fixtures hold one waiting request: two more make three, and the form's is refused
        for (int i = 0; i < 2; i++) {
            JournalControllerTestConfig.ECOLOGY.journalCommand().sightings().recordIdentified(
                    NaturalistName.of(PATRICK), List.of(), List.of(), Instant.parse("2026-05-03T10:00:00Z"), null,
                    null, null, null, IdentifyRow.of(ImageUpload.of(ImageFixtures.decodableJpeg()), "a bee", null,
                            null));
        }

        String html = mockMvc.perform(identifyingNewSighting(true)
                .param("participantMode", "identify").param("participantRef", ""))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("You have 3 identifications in progress — check back when one finishes.")
                .contains("on the borage, mid-morning");
        assertThat(waiting()).hasSize(3);

        assertThat(database.counts().violations("JournalController.recordSighting.pendingWithinLimit")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void recordSighting_storeBusy_formAgain() throws Exception {
        assertRecordRefusedBusy(new BulkheadFullException("Bulkhead 'image.store.write' is full"));
    }

    @Test
    void recordSighting_storeTimedOut_formAgain() throws Exception {
        assertRecordRefusedBusy(storeTimeout());
    }

    @Test
    void editSighting_storeBusy_formAgain() throws Exception {
        assertCorrectionRefusedBusy(new BulkheadFullException("Bulkhead 'image.store.write' is full"));
    }

    @Test
    void editSighting_storeTimedOut_formAgain() throws Exception {
        assertCorrectionRefusedBusy(storeTimeout());
    }

    @Test
    void editSighting_unidentified_showsToggle() throws Exception {
        mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                .requestAttr(HAS_VISION, true))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains(TOGGLE));
    }

    @Test
    void editSighting_identifyRow_submitsTheCorrection() throws Exception {
        int before = identification.calls();

        mockMvc.perform(multipart("/journal/sightings/" + BEE_ON_BORAGE + "/edit")
                .file(identifyPhoto())
                .param("identifyTarget", "the caterpillar")
                .param("observedOn", "2026-04-06T13:30")
                .param("participantMode", "search").param("participantRef", HONEY_BEE)
                .param("participantCount", "3").param("participantStage", "")
                .param("participantMode", "search").param("participantRef", BORAGE)
                .param("participantCount", "").param("participantStage", "")
                .param("participantMode", "identify").param("participantRef", "")
                .param("participantCount", "").param("participantStage", "larva")
                .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/journal"))
                .andExpect(flash().attribute("submitted", true));

        assertThat(identification.calls()).isEqualTo(before);
        assertThat(waiting()).anySatisfy(request -> {
            assertThat(request.correcting()).isEqualTo(TestEcologyIdentifiers.Sightings.BeeOnBorage.id);
            assertThat(request.target()).isEqualTo("the caterpillar");
            assertThat(request.stage()).isEqualTo("larva");
        });
        String page = mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(page).as("the sighting waits for the answer").doesNotContain("battus philenor");
    }

    private List<PendingIdentification> waiting() {
        return JournalControllerTestConfig.ECOLOGY.journalQuery().identifications()
                .forNaturalist(NaturalistName.of(PATRICK), PageRequest.console(0)).stream()
                .filter(PendingIdentification::waiting)
                .toList();
    }

    private int sightingCount() {
        return JournalControllerTestConfig.ECOLOGY.journalQuery().sightings()
                .forNaturalist(NaturalistName.of(PATRICK), PageRequest.console(0)).content().size();
    }

    private static MockMultipartHttpServletRequestBuilder identifyingNewSighting(boolean vision) {
        MockMultipartHttpServletRequestBuilder request = multipart("/journal/sightings/new");
        request.file(identifyPhoto())
                .param("identifyTarget", "the bee on the borage")
                .param("observedOn", "2026-05-03T10:00")
                .param("notes", "on the borage, mid-morning")
                .requestAttr(CURRENT_NATURALIST, PATRICK);
        if (vision) {
            request.requestAttr(HAS_VISION, true);
        }
        return request;
    }

    /** A write past its timeout, as the resilience adapter throws it: its own type, carrying the timeout as cause. */
    private static RuntimeException storeTimeout() {
        return new IllegalStateException("Timeout 'image.store.write' exceeded its configured duration",
                new TimeoutException());
    }

    /** The new-sighting form with an identify row, its photo store failing with {@code busy}: the form again, unqueued. */
    private void assertRecordRefusedBusy(RuntimeException busy) throws Exception {
        int before = waiting().size();
        JournalControllerTestConfig.IMAGE_STORE.failStores(busy);
        String html;
        try {
            html = mockMvc.perform(identifyingNewSighting(true)
                    .param("participantMode", "identify").param("participantRef", ""))
                    .andExpect(status().isUnprocessableContent())
                    .andReturn().getResponse().getContentAsString();
        } finally {
            JournalControllerTestConfig.IMAGE_STORE.recover();
        }

        assertThat(html).contains(STORE_BUSY).contains("on the borage, mid-morning");
        assertThat(waiting()).as("nothing was submitted").hasSize(before);
        assertThat(database.counts().violations("JournalController.recordSighting.notBusy")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("warn"));
    }

    /** The edit form with an identify row, its photo store failing with {@code busy}: the form again, unqueued. */
    private void assertCorrectionRefusedBusy(RuntimeException busy) throws Exception {
        int before = waiting().size();
        JournalControllerTestConfig.IMAGE_STORE.failStores(busy);
        String html;
        try {
            html = mockMvc.perform(multipart("/journal/sightings/" + BEE_ON_BORAGE + "/edit")
                    .file(identifyPhoto())
                    .param("identifyTarget", "the caterpillar")
                    .param("observedOn", "2026-04-06T13:30")
                    .param("participantMode", "search").param("participantRef", HONEY_BEE)
                    .param("participantCount", "3").param("participantStage", "")
                    .param("participantMode", "identify").param("participantRef", "")
                    .param("participantCount", "").param("participantStage", "larva")
                    .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                    .andExpect(status().isUnprocessableContent())
                    .andReturn().getResponse().getContentAsString();
        } finally {
            JournalControllerTestConfig.IMAGE_STORE.recover();
        }

        assertThat(html).contains(STORE_BUSY);
        assertThat(waiting()).as("nothing was submitted").hasSize(before);
        assertThat(database.counts().violations("JournalController.correctSighting.notBusy")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("warn"));
    }

    private static MockMultipartFile identifyPhoto() {
        return new MockMultipartFile("identifyPhoto", "bee.jpg", "image/jpeg", ImageFixtures.decodableJpeg());
    }

}
