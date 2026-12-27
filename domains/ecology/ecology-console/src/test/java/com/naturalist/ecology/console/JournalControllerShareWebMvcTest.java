package com.naturalist.ecology.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sharing a journal photo from the sighting page: {@code POST /journal/photos/{id}/share} submits it for review for one
 * organism it shows, and the page shows where the share stands. Patrick owns the bees-on-borage sighting; Delia owns the
 * other one named here.
 */
@WebMvcTest
class JournalControllerShareWebMvcTest {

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
    private static final String DELIAS_SIGHTING = "026ec000-0004-7000-8000-ec0100000004";
    private static final String HONEY_BEE = "insects|SPECIES|apis-mellifera";
    private static final String BORAGE = "plants|SPECIES|borago-officinalis";

    @Autowired
    MockMvc mockMvc;

    @Test
    void share_taggedPhoto_showsSubmitted() throws Exception {
        String photo = taggedPhoto(BEE_ON_BORAGE, PATRICK, HONEY_BEE);

        mockMvc.perform(post(shareAction(photo)).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("subject", HONEY_BEE).param("back", SIGHTING_PAGE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE));

        String page = sightingPage();
        assertThat(page).contains("Submitted for review").contains("apis mellifera");
        assertThat(page).as("a photo under review offers no second share").doesNotContain(shareAction(photo));
    }

    @Test
    void share_untaggedPhoto_offersAShareButtonPerTag() throws Exception {
        String photo = taggedPhoto(BEE_ON_BORAGE, PATRICK, HONEY_BEE);

        String page = sightingPage();
        assertThat(page).contains("action=\"" + shareAction(photo) + "\"")
                .contains("name=\"subject\" value=\"" + HONEY_BEE + "\"")
                .doesNotContain("name=\"subject\" value=\"" + BORAGE + "\"")
                .contains("Share on the apis mellifera page");
    }

    @Test
    void share_returned_showsNoteAndButtonAgain() throws Exception {
        String photo = taggedPhoto(BEE_ON_BORAGE, PATRICK, HONEY_BEE);
        share(photo, HONEY_BEE);
        JournalControllerTestConfig.ECOLOGY.photoReviewCommand().returnWithNote(idOf(photo), "Out of focus.");

        String page = sightingPage();
        assertThat(page).contains("Returned: Out of focus.");
        assertThat(page).as("a returned photo may be shared again").contains("action=\"" + shareAction(photo) + "\"");
    }

    @Test
    void share_shared_showsShared() throws Exception {
        String photo = taggedPhoto(BEE_ON_BORAGE, PATRICK, HONEY_BEE);
        share(photo, HONEY_BEE);
        JournalControllerTestConfig.ECOLOGY.photoReviewCommand().approve(idOf(photo));

        String page = sightingPage();
        assertThat(page).contains("Shared").contains("apis mellifera").doesNotContain("Submitted for review");
        assertThat(page).doesNotContain(shareAction(photo));
    }

    @Test
    void share_otherNaturalistsPhoto_404() throws Exception {
        String hers = taggedPhoto(DELIAS_SIGHTING, DELIA, BORAGE);

        mockMvc.perform(post(shareAction(hers)).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("subject", BORAGE).param("back", SIGHTING_PAGE))
                .andExpect(status().isNotFound());
    }

    @Test
    void share_anOrganismThePhotoDoesNotShow_isRefused_andSubmitsNothing() throws Exception {
        String photo = taggedPhoto(BEE_ON_BORAGE, PATRICK, HONEY_BEE);

        mockMvc.perform(post(shareAction(photo)).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("subject", BORAGE).param("back", SIGHTING_PAGE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE + "?error=share"));

        assertThat(sightingPage()).doesNotContain("Submitted for review");
        assertThat(counts.violations("EcologyPhotoCommandImpl.submit.subjectShown")).hasSize(1);
        assertThat(counts.violations("JournalController.sharePhoto.shareAccepted")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void share_aSubjectThatNamesNoOrganism_isRefused_andCountedAsTheReference() throws Exception {
        String photo = taggedPhoto(BEE_ON_BORAGE, PATRICK, HONEY_BEE);

        mockMvc.perform(post(shareAction(photo)).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("subject", "no organism").param("back", SIGHTING_PAGE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(SIGHTING_PAGE + "?error=share"));

        assertThat(counts.violations("JournalController.sharePhoto.subjectRef")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void share_withAnOffSiteBack_redirectsToTheJournal() throws Exception {
        String photo = taggedPhoto(BEE_ON_BORAGE, PATRICK, HONEY_BEE);

        mockMvc.perform(post(shareAction(photo)).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("subject", HONEY_BEE).param("back", "//example.com/journal"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/journal"));
        assertThat(counts.violations("JournalController.sharePhoto.backIsLocal")).hasSize(1);
    }

    @Test
    void tagPhoto_droppingTheSharedOrganism_saysTheTagStays() throws Exception {
        String photo = taggedPhoto(BEE_ON_BORAGE, PATRICK, HONEY_BEE);
        share(photo, HONEY_BEE);

        String redirect = mockMvc.perform(post(photo + "/tags").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("shows", BORAGE))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(redirect).isNotNull();
        String page = mockMvc.perform(get(redirect).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andReturn().getResponse().getContentAsString();
        assertThat(page).contains("This photo is submitted for apis mellifera; it keeps that tag.");
    }

    @Test
    void sighting_shareKept_withAnUnreadablePhotoId_rendersWithoutTheName_andCountsIt() throws Exception {
        mockMvc.perform(get(SIGHTING_PAGE).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("error", "shareKept").param("photo", "x".repeat(400)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "This photo is shared for an organism it shows; it keeps that tag.")));
        assertThat(counts.violations("JournalController.sighting.photo")).hasSize(1);
        assertThat(counts.violations("JournalController.sighting.photoOfSighting")).isEmpty();
    }

    @Test
    void sighting_shareKept_withAnotherSightingsPhotoId_rendersWithoutTheName_andCountsIt() throws Exception {
        mockMvc.perform(get(SIGHTING_PAGE).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("error", "shareKept")
                .param("photo", NamedValues.value(TestEcologyIdentifiers.NotFound.photo).toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "This photo is shared for an organism it shows; it keeps that tag.")));
        assertThat(counts.violations("JournalController.sighting.photo")).isEmpty();
        assertThat(counts.violations("JournalController.sighting.photoOfSighting")).hasSize(1);
    }

    @Test
    void correctSighting_droppingTheSharedOrganism_saysTheSightingKeepsIt() throws Exception {
        String photo = taggedPhoto(BEE_ON_BORAGE, PATRICK, HONEY_BEE);
        share(photo, HONEY_BEE);

        String page = mockMvc.perform(post(SIGHTING_PAGE + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-04-06T13:30").param("participantRef", BORAGE))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("A photo of this sighting is submitted or shared for apis mellifera, so the sighting keeps it.");
    }

    private void share(String photo, String subject) throws Exception {
        mockMvc.perform(post(shareAction(photo)).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("subject", subject).param("back", SIGHTING_PAGE))
                .andExpect(status().is3xxRedirection());
    }

    private String sightingPage() throws Exception {
        return mockMvc.perform(get(SIGHTING_PAGE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** Uploads a photo to the sighting as {@code who}, tags it with {@code tag}, and returns its path in the journal. */
    private String taggedPhoto(String sighting, String who, String tag) throws Exception {
        mockMvc.perform(multipart("/journal/sightings/" + sighting + "/photos")
                .file(new MockMultipartFile("image", "photo.jpg", "image/jpeg", ImageFixtures.decodableJpeg()))
                .requestAttr(CURRENT_NATURALIST, who))
                .andExpect(status().is3xxRedirection());
        String page = mockMvc.perform(get("/journal/sightings/" + sighting).requestAttr(CURRENT_NATURALIST, who))
                .andReturn().getResponse().getContentAsString();
        Matcher link = Pattern.compile("(/journal/sightings/" + sighting + "/photos/[0-9a-f-]{36})/delete\"")
                .matcher(page);
        assertThat(link.find()).as("the sighting page links its photo").isTrue();
        String photo = link.group(1);
        mockMvc.perform(post(photo + "/tags").requestAttr(CURRENT_NATURALIST, who).param("shows", tag))
                .andExpect(status().is3xxRedirection());
        return photo;
    }

    private static String shareAction(String photo) {
        return "/journal/photos/" + photo.substring(photo.lastIndexOf('/') + 1) + "/share";
    }

    private static SightingPhotoId idOf(String photo) {
        return SightingPhotoId.of(UUID.fromString(photo.substring(photo.lastIndexOf('/') + 1)));
    }
}
