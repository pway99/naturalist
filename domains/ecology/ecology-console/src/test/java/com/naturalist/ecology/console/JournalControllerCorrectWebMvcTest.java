package com.naturalist.ecology.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.EcologyScriptedIdentificationCommand;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.identification.CorrectionLinks;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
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
import java.util.Set;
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
    private static final String HAS_VISION = "naturalist.hasVision";
    private static final String POLISTES_AURIFER_PAGE = "https://eol.org/pages/985049";
    private static final String BUGGUIDE = "https://bugguide.net/node/view/12345";
    private static final String EOL_PLACEHOLDER =
            "EOL page, e.g. https://eol.org/pages/985049 — then any other sources, one per line";
    private static final String CORRECT_SENTENCE =
            "Use \"Correct the identification\" to move it to another organism.";

    @Autowired
    MockMvc mockMvc;

    private final EcologyScriptedIdentificationCommand identification =
            JournalControllerTestConfig.ECOLOGY.identificationCommand();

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

        assertThat(counts.violations("JournalController.correctIdentification.entryFound")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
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

        assertThat(counts.violations("JournalController.correctIdentification.correctionAccepted")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void correct_withNothingChosen_comesBackWithTheReason_andCountsIt() throws Exception {
        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK).param("from", HONEY_BEE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE + "?error=correct"));

        assertThat(counts.violations("JournalController.correctIdentification.to")).hasSize(1);
    }

    @Test
    void sightingPage_rendersEolForm() throws Exception {
        String page = HtmlUtils.htmlUnescape(sightingPage());

        assertThat(page).contains("Or give its EOL page").contains("name=\"links\"")
                .contains("placeholder=\"" + EOL_PLACEHOLDER + "\"");
        int form = page.indexOf("name=\"links\"");
        assertThat(page.lastIndexOf("name=\"from\" value=\"" + HONEY_BEE + "\"", form))
                .as("the EOL form corrects the participant it sits under").isPositive();
    }

    @Test
    void links_correctsToCataloguedRank() throws Exception {
        identification.catalogues(JournalControllerTestConfig.POLISTES_AURIFER);
        int before = identification.catalogueCalls();

        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true)
                .param("from", HONEY_BEE).param("links", POLISTES_AURIFER_PAGE + "\n" + BUGGUIDE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE));

        assertThat(identification.catalogueCalls()).isEqualTo(before + 1);
        CorrectionLinks links = identification.lastLinks();
        assertThat(links).isNotNull();
        assertThat(links.page()).isEqualTo(EolPageId.of("985049"));
        assertThat(links.citations()).hasSize(1);
        assertThat(identification.lastVisionEntitled()).isTrue();
        Sighting corrected = JournalControllerTestConfig.ECOLOGY.journalQuery().sightings()
                .forNaturalistAndId(NaturalistName.of(PATRICK), TestEcologyIdentifiers.Sightings.BeeOnBorage.id)
                .orElseThrow();
        assertThat(corrected.participants()).extracting(Participant::subject)
                .contains(JournalControllerTestConfig.POLISTES_AURIFER)
                .doesNotContain(JournalControllerTestConfig.HONEY_BEE);
    }

    @Test
    void links_toARankTheCatalogueDoesNotHoldYet_corrects() throws Exception {
        assertThat(JournalControllerTestConfig.CATALOG.findBySlug("polistes-aurifer"))
                .as("the catalogue was built before the correction created the rank").isEmpty();
        identification.catalogues(JournalControllerTestConfig.POLISTES_AURIFER);

        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true)
                .param("from", HONEY_BEE).param("links", POLISTES_AURIFER_PAGE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE));

        Sighting corrected = JournalControllerTestConfig.ECOLOGY.journalQuery().sightings()
                .forNaturalistAndId(NaturalistName.of(PATRICK), TestEcologyIdentifiers.Sightings.BeeOnBorage.id)
                .orElseThrow();
        assertThat(corrected.participants()).extracting(Participant::subject)
                .contains(JournalControllerTestConfig.POLISTES_AURIFER);
    }

    @Test
    void withoutVisionAttribute_passesFalse() throws Exception {
        identification.catalogues(JournalControllerTestConfig.POLISTES_AURIFER);

        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("from", HONEY_BEE).param("links", POLISTES_AURIFER_PAGE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE));

        assertThat(identification.lastVisionEntitled()).isFalse();
    }

    @Test
    void notAParticipant_cataloguesNothing() throws Exception {
        identification.catalogues(JournalControllerTestConfig.POLISTES_AURIFER);
        int before = identification.catalogueCalls();

        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true)
                .param("from", PIPEVINE_SWALLOWTAIL).param("links", POLISTES_AURIFER_PAGE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE + "?error=correct"));

        assertThat(identification.catalogueCalls()).isEqualTo(before);
        assertThat(counts.violations("EcologySightingCommandImpl.correctIdentification.fromIsParticipant")).hasSize(1);
    }

    @Test
    void anotherNaturalistsSighting_cataloguesNothing() throws Exception {
        identification.catalogues(JournalControllerTestConfig.POLISTES_AURIFER);
        int before = identification.catalogueCalls();

        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, DELIA).requestAttr(HAS_VISION, true)
                .param("from", HONEY_BEE).param("links", POLISTES_AURIFER_PAGE))
                .andExpect(status().isNotFound());

        assertThat(identification.catalogueCalls()).isEqualTo(before);

        assertThat(counts.violations("JournalController.correctIdentification.entryFound")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void bothToAndLinks_refused() throws Exception {
        identification.catalogues(JournalControllerTestConfig.POLISTES_AURIFER);
        int before = identification.catalogueCalls();

        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("from", HONEY_BEE).param("to", PIPEVINE_SWALLOWTAIL).param("links", POLISTES_AURIFER_PAGE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE + "?error=correct"));

        assertThat(identification.catalogueCalls()).isEqualTo(before);
        assertThat(counts.violations("JournalController.correctIdentification.toOrLinks")).hasSize(1);
    }

    @Test
    void badLinks_showsMessage() throws Exception {
        int before = identification.catalogueCalls();

        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("from", HONEY_BEE).param("links", "https://eol.org/pages/985049 https://eol.org/pages/31072"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE + "?error=correctLinks"));

        assertThat(identification.catalogueCalls()).isEqualTo(before);
        assertThat(HtmlUtils.htmlUnescape(page(SIGHTING_PAGE + "?error=correctLinks")))
                .contains("give exactly one EOL page");
    }

    /**
     * A typo in the links is expected traffic (B1): answered at the edge, counted at INFO under the controller, and
     * never handed to {@code parse}, whose ERROR backstop counts nothing.
     */
    @Test
    void linksTypo_countedAtInfoAtTheEdge_parseNeverRefuses() throws Exception {
        int before = identification.catalogueCalls();

        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("from", HONEY_BEE).param("links", "https://eol.org/pages/985049\nbugguide.net/node/7546"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE + "?error=correctLinks"));

        assertThat(identification.catalogueCalls()).isEqualTo(before);
        assertThat(counts.violations("JournalController.correctIdentification.linksAreWebAddresses"))
                .singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo(Level.INFO.tagValue()));
        assertThat(counts.violationsUnder("CorrectionLinks.parse")).as("parse is never reached").isEmpty();
        assertThat(counts.violations()).as("nothing counted at ERROR")
                .noneMatch(count -> Level.ERROR.tagValue().equals(count.level()));
    }

    @Test
    void needsVision_showsMessage() throws Exception {
        identification.refuseCatalogue(new IdentificationRefused(IdentificationRefused.Reason.NEEDS_VISION, null,
                null));

        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("from", HONEY_BEE).param("links", POLISTES_AURIFER_PAGE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE + "?error=correctRefused&reason=NEEDS_VISION"));

        assertThat(HtmlUtils.htmlUnescape(page(SIGHTING_PAGE + "?error=correctRefused&reason=NEEDS_VISION")))
                .contains("Adding a new organism to the catalogue needs identification access");
    }

    @Test
    void rankNotIdentifiable_namesTheRankWithItsArticle() throws Exception {
        identification.refuseCatalogue(new IdentificationRefused(
                IdentificationRefused.Reason.RANK_NOT_IDENTIFIABLE, "infraorder", null));

        String redirect = SIGHTING_PAGE + "?error=correctRefused&reason=RANK_NOT_IDENTIFIABLE&detail=infraorder";
        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("from", HONEY_BEE).param("links", POLISTES_AURIFER_PAGE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(redirect));

        assertThat(HtmlUtils.htmlUnescape(page(redirect)))
                .contains("That EOL page is an infraorder, not an order, family, genus or species");

        assertThat(counts.violations("JournalController.correctIdentification.pageAccepted")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void unknownReason_isCounted_andShowsTheGeneralSentence() throws Exception {
        String page = HtmlUtils.htmlUnescape(page(SIGHTING_PAGE + "?error=correctRefused&reason=NOT_A_REASON"));

        assertThat(page).contains("The catalogue could not take that EOL page");
        assertThat(counts.violations("JournalController.sighting.reason")).hasSize(1);
    }

    @Test
    void receiverRefusal_showsTheCatalogueSentence() throws Exception {
        identification.refuseCatalogue(new InvariantViolationException("insects.catalogue", Set.of()));

        mockMvc.perform(post(CORRECT).requestAttr(CURRENT_NATURALIST, PATRICK).requestAttr(HAS_VISION, true)
                .param("from", HONEY_BEE).param("links", POLISTES_AURIFER_PAGE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE + "?error=correctPage"));

        assertThat(HtmlUtils.htmlUnescape(page(SIGHTING_PAGE + "?error=correctPage")))
                .contains("The catalogue could not take that EOL page");

        assertThat(counts.violations("JournalController.correctIdentification.correctionAccepted")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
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

        assertThat(counts.violations("JournalController.correctSighting.shareSubjectKept")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
        assertThat(counts.violations("JournalController.tagPhoto.shareSubjectKept")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    private String sightingPage() throws Exception {
        return page(SIGHTING_PAGE);
    }

    private String page(String url) throws Exception {
        return mockMvc.perform(get(url).requestAttr(CURRENT_NATURALIST, PATRICK))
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
