package com.naturalist.ecology.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.HtmlUtils;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Correcting a participant's identification from the sighting page: each participant offers "Correct the
 * identification", its own catalogued ancestors first and then the organism picker, posting to
 * {@code POST /journal/sightings/{id}/correct}. Patrick owns the bees-on-borage sighting.
 */
@WebMvcTest
class JournalControllerCorrectWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = JournalControllerTestConfig.DATABASE;

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";
    private static final String PATRICK = "patrick-way";
    private static final String DELIA = "delia-durrell";
    private static final String BEE_ON_BORAGE = NamedValues.value(TestEcologyIdentifiers.Sightings.BeeOnBorage.id)
            .toString();
    private static final String SIGHTING_PAGE = "/journal/sightings/" + BEE_ON_BORAGE;
    private static final String CORRECT = SIGHTING_PAGE + "/correct";
    private static final String HONEY_BEE = "insects|SPECIES|apis-mellifera";
    private static final String APIS = "insects|GENUS|apis";
    private static final String APIDAE = "insects|FAMILY|apidae";
    private static final String BORAGE = "plants|SPECIES|borago-officinalis";
    private static final String PIPEVINE_SWALLOWTAIL = "insects|SPECIES|battus-philenor";
    private static final String CORRECT_SENTENCE =
            "Use \"Correct the identification\" to move it to another organism.";

    @Autowired
    MockMvc mockMvc;

    @Test
    void correct_showsAncestorsFirst() throws Exception {
        JournalControllerTestConfig.ECOLOGY.sharedPhotoReceivers().listAncestors(JournalControllerTestConfig.HONEY_BEE,
                List.of(JournalControllerTestConfig.APIS, JournalControllerTestConfig.APIDAE));

        String page = sightingPage();

        assertThat(page).contains("Correct the identification").contains("action=\"" + CORRECT + "\"");
        int genus = page.indexOf("name=\"to\" value=\"" + APIS + "\"");
        int family = page.indexOf("name=\"to\" value=\"" + APIDAE + "\"");
        int picker = page.indexOf("Search for the organism it is");
        assertThat(genus).as("the genus is offered").isPositive();
        assertThat(family).as("the family after the genus").isGreaterThan(genus);
        assertThat(picker).as("the picker after the ancestors").isGreaterThan(family);
        assertThat(page).contains("apis (genus)").contains("apidae (family)");
    }

    @Test
    void correct_toAnotherOrganism_movesTheParticipantAndRedirects() throws Exception {
        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("from", HONEY_BEE).param("to", PIPEVINE_SWALLOWTAIL))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE));

        Sighting corrected = JournalControllerTestConfig.ECOLOGY.journalQuery().sightings()
                .forNaturalistAndId(NaturalistName.of(PATRICK), TestEcologyIdentifiers.Sightings.BeeOnBorage.id)
                .orElseThrow();
        assertThat(corrected.participants()).extracting(Participant::subject)
                .contains(JournalControllerTestConfig.PIPEVINE_SWALLOWTAIL)
                .doesNotContain(JournalControllerTestConfig.HONEY_BEE);
    }

    @Test
    void correct_anotherNaturalistsSighting_isNotFound() throws Exception {
        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, DELIA)
                .param("from", HONEY_BEE).param("to", APIS))
                .andExpect(status().isNotFound());
    }

    @Test
    void correct_toAnOrganismNotInTheCatalogue_comesBackWithTheReason() throws Exception {
        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("from", HONEY_BEE).param("to", "plants|SPECIES|trifolium-repens"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE + "?error=correct"));

        assertThat(mockMvc.perform(get(SIGHTING_PAGE + "?error=correct").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andReturn().getResponse().getContentAsString())
                .contains("That correction could not be saved");
    }

    @Test
    void correct_withNothingChosen_comesBackWithTheReason_andCountsIt() throws Exception {
        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK).param("from", HONEY_BEE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE + "?error=correct"));

        assertThat(counts.violations("JournalController.correctIdentification.to")).hasSize(1);
    }

    @Test
    void editForm_dropSharedSubject_pointsToCorrect() throws Exception {
        String photo = taggedPhoto(HONEY_BEE);
        mockMvc.perform(post("/journal/photos/" + photo.substring(photo.lastIndexOf('/') + 1) + "/share")
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("subject", HONEY_BEE).param("back", SIGHTING_PAGE))
                .andExpect(status().is3xxRedirection());

        String page = mockMvc.perform(post(SIGHTING_PAGE + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-04-06T13:30").param("participantRef", BORAGE))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(HtmlUtils.htmlUnescape(page)).contains(
                "A photo of this sighting is submitted or shared for apis mellifera, so the sighting keeps it. "
                        + CORRECT_SENTENCE);

        String retag = mockMvc.perform(post(photo + "/tags").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("shows", BORAGE))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        assertThat(retag).isNotNull();
        String retagPage = mockMvc.perform(get(retag).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andReturn().getResponse().getContentAsString();
        assertThat(HtmlUtils.htmlUnescape(retagPage))
                .contains("This photo is submitted for apis mellifera; it keeps that tag. " + CORRECT_SENTENCE);
    }

    private String sightingPage() throws Exception {
        return mockMvc.perform(get(SIGHTING_PAGE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** Uploads a photo to Patrick's sighting, tags it with {@code tag}, and returns its path in the journal. */
    private String taggedPhoto(String tag) throws Exception {
        mockMvc.perform(multipart(SIGHTING_PAGE + "/photos")
                .file(new MockMultipartFile("image", "photo.jpg", "image/jpeg", ImageFixtures.decodableJpeg()))
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().is3xxRedirection());
        Matcher link = Pattern.compile("(/journal/sightings/" + BEE_ON_BORAGE + "/photos/[0-9a-f-]{36})/delete\"")
                .matcher(sightingPage());
        assertThat(link.find()).as("the sighting page links its photo").isTrue();
        String photo = link.group(1);
        mockMvc.perform(post(photo + "/tags").requestAttr(CURRENT_NATURALIST, PATRICK).param("shows", tag))
                .andExpect(status().is3xxRedirection());
        return photo;
    }
}
