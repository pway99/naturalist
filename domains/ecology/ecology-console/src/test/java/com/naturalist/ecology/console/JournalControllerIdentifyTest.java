package com.naturalist.ecology.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.EcologyScriptedIdentificationCommand;
import com.naturalist.identification.IdentificationOutcome;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.Identification;
import com.naturalist.observation.test.ImageFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The sighting form's per-row toggle between searching the catalogue and identifying from a photo, as a
 * {@code @WebMvcTest} slice. The identification is the ecology test context's scripted one: no model runs, and its
 * call count says whether a save spent an identification.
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
    private static final String IDENTIFY_MODE = "name=\"participantMode\" value=\"identify\"";
    private static final Identification IDENTIFICATION =
            new Identification(0.9, "Banded abdomen and pollen baskets.", List.of());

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
    void recordSighting_identifyRow_redirectsToSighting() throws Exception {
        identification.answer(received(JournalControllerTestConfig.HONEY_BEE, "Routed by its class."));
        int before = identification.calls();

        MvcResult result = mockMvc.perform(identifyingNewSighting(true)
                        .param("participantMode", "search").param("participantRef", BORAGE)
                        .param("participantCount", "").param("participantStage", "")
                        .param("participantMode", "identify").param("participantRef", "")
                        .param("participantCount", "2").param("participantStage", "adult"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("routed", "Routed by its class."))
                .andReturn();

        assertThat(identification.calls()).isEqualTo(before + 1);
        String redirect = result.getResponse().getRedirectedUrl();
        assertThat(redirect).matches("/journal/sightings/[0-9a-f-]{36}");
        String page = mockMvc.perform(get(redirect).requestAttr(CURRENT_NATURALIST, PATRICK)
                        .flashAttr("routed", "Routed by its class."))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(page).contains("apis mellifera").contains("borago officinalis").contains("Routed by its class.")
                .doesNotContain("EOL could not check this answer");
    }

    @Test
    void recordSighting_identifyRowNotCheckedAgainstEol_sightingPageSaysTheModelPlacedIt() throws Exception {
        identification.answer(new IdentificationOutcome.Received(JournalControllerTestConfig.HONEY_BEE, null,
                Boolean.FALSE, IDENTIFICATION));

        MvcResult result = mockMvc.perform(identifyingNewSighting(true)
                        .param("participantMode", "identify").param("participantRef", "")
                        .param("participantCount", "").param("participantStage", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("routedNotCheckedAgainstEol", true))
                .andReturn();

        mockMvc.perform(get(result.getResponse().getRedirectedUrl()).requestAttr(CURRENT_NATURALIST, PATRICK)
                        .flashAttrs(result.getFlashMap()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "EOL could not check this answer, so it was placed by the model's own names.")));
    }

    @Test
    void recordSighting_notKept_formAgainWithModelsAnswer() throws Exception {
        identification.answer(new IdentificationOutcome.NotKept(IdentificationOutcome.Reason.NOT_FOUND, null, null,
                null, "I see only a leaf."));
        int before = identification.calls();

        String html = mockMvc.perform(identifyingNewSighting(true)
                        .param("participantMode", "search").param("participantRef", BORAGE)
                        .param("participantCount", "4").param("participantStage", "")
                        .param("participantMode", "identify").param("participantRef", "")
                        .param("participantCount", "2").param("participantStage", "adult"))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(identification.calls()).isEqualTo(before + 1);
        assertThat(html).contains("find the bee on the borage in this photo.")
                .contains("I see only a leaf.")
                .contains("value=\"" + BORAGE + "\"").contains("value=\"4\"")
                .contains("value=\"2\"").contains("value=\"adult\"")
                .contains("on the borage, mid-morning")
                .doesNotContain(IDENTIFY_MODE);
    }

    @Test
    void recordSighting_identifyRowWithoutVision_refusedWithoutCall() throws Exception {
        identification.answer(received(JournalControllerTestConfig.HONEY_BEE, null));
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
        identification.answer(received(JournalControllerTestConfig.HONEY_BEE, null));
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
    void recordSighting_budgetExhausted_formAgain() throws Exception {
        identification.refuse(new IdentificationRefused(IdentificationRefused.Reason.BUDGET_EXHAUSTED, "PER_USER",
                null));

        String html = mockMvc.perform(identifyingNewSighting(true)
                        .param("participantMode", "identify").param("participantRef", ""))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("reached your daily identification limit.")
                .contains("on the borage, mid-morning")
                .contains(IDENTIFY_MODE);
    }

    @Test
    void editSighting_alreadyIdentified_noToggle() throws Exception {
        mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                        .requestAttr(HAS_VISION, true))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).contains(TOGGLE));
        identification.answer(received(JournalControllerTestConfig.HONEY_BEE, null));
        String identified = mockMvc.perform(identifyingNewSighting(true)
                        .param("participantMode", "identify").param("participantRef", ""))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        String html = mockMvc.perform(get(identified + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                        .requestAttr(HAS_VISION, true))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).doesNotContain(TOGGLE).doesNotContain("identifyPhoto");
    }

    @Test
    void editSighting_identifyRow_addsParticipant() throws Exception {
        identification.answer(received(JournalControllerTestConfig.PIPEVINE_SWALLOWTAIL, null));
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
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl())
                        .isEqualTo("/journal/sightings/" + BEE_ON_BORAGE));

        assertThat(identification.calls()).isEqualTo(before + 1);
        String page = mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(page).contains("battus philenor").contains("larva").contains("apis mellifera");
    }

    @Test
    void editSighting_alreadyIdentified_handMadePost_refusedWithoutCall() throws Exception {
        identification.answer(received(JournalControllerTestConfig.HONEY_BEE, null));
        String identified = mockMvc.perform(identifyingNewSighting(true)
                        .param("participantMode", "identify").param("participantRef", ""))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        identification.answer(received(JournalControllerTestConfig.PIPEVINE_SWALLOWTAIL, null));
        int before = identification.calls();

        String html = mockMvc.perform(multipart(identified + "/edit")
                        .file(identifyPhoto())
                        .param("identifyTarget", "the caterpillar")
                        .param("observedOn", "2026-05-03T10:00")
                        .param("notes", "a second look")
                        .param("participantMode", "search").param("participantRef", HONEY_BEE)
                        .param("participantMode", "identify").param("participantRef", "")
                        .requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(identification.calls()).isEqualTo(before);
        assertThat(html).contains("This sighting already has an identification from a photo.")
                .doesNotContain(TOGGLE);
        String page = mockMvc.perform(get(identified).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(page).contains("on the borage, mid-morning").doesNotContain("a second look")
                .doesNotContain("battus philenor");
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

    private static MockMultipartFile identifyPhoto() {
        return new MockMultipartFile("identifyPhoto", "bee.jpg", "image/jpeg", ImageFixtures.decodableJpeg());
    }

    private static IdentificationOutcome.Received received(EntityRef landing, String routingNote) {
        return new IdentificationOutcome.Received(landing, routingNote, Boolean.TRUE, IDENTIFICATION);
    }
}
