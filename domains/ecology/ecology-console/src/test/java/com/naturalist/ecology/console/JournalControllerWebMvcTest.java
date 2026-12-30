package com.naturalist.ecology.console;

import com.naturalist.test.observability.ObserverCount;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.EcologySightingTestEntitySource;
import com.naturalist.ecology.journal.EcologyStoryTestEntitySource;
import com.naturalist.ecology.journal.EcologyStakeoutInfoTestEntitySource;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.LookedWhere;
import com.naturalist.ecology.journal.Stakeout;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.Story;
import com.naturalist.ecology.journal.StakeoutInfo;
import com.naturalist.ecology.journal.StakeoutFind;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.ZoneSharing;
import com.naturalist.zone.ZoneType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The journal pages as a DB-free, scan-free, security-free {@code @WebMvcTest} slice ({@link JournalControllerTestConfig}).
 * The signed-in naturalist is the {@code naturalist.currentNaturalistName} request attribute. Patrick owns the
 * fixture entries named here; Delia owns the others, and none of her notes may reach Patrick.
 */
@WebMvcTest
class JournalControllerWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = JournalControllerTestConfig.DATABASE;

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";
    private static final String PATRICK = "patrick-way";
    private static final String DELIA = "delia-durrell";
    private static final String BEE_ON_BORAGE = NamedValues.value(TestEcologyIdentifiers.Sightings.BeeOnBorage.id)
            .toString();
    private static final String SECOND_SIGHTING = NamedValues.value(TestEcologyIdentifiers.Sightings.PipevineLarvae.id)
            .toString();
    private static final String DELIAS_SIGHTING = "026ec000-0004-7000-8000-ec0100000004";
    private static final String DELIAS_STAKEOUT = "026ec000-0004-7000-8000-ec0200000004";
    private static final String DELIAS_STORY = "026ec000-0003-7000-8000-ec0300000003";
    private static final String DELIAS_NOTE = "shown to the school group";
    private static final String BORAGE_BEES_STAKEOUT = NamedValues.value(TestEcologyIdentifiers.Stakeouts.BorageBees.id)
            .toString();
    private static final String BORAGE_AFTERNOON = NamedValues.value(TestEcologyIdentifiers.Stories.BorageAfternoon.id)
            .toString();
    private static final String V4 = "3f1b8a0e-5c2d-4b7a-9e61-0a1b2c3d4e5f";
    private static final String BORAGE = "plants|SPECIES|borago-officinalis";
    private static final String HONEY_BEE = "insects|SPECIES|apis-mellifera";
    private static final String BACKYARD = NamedValues.value(TestZoneIdentifiers.Zone.Backyard.id).toString();
    private static final String WHITE_CLOVER = "plants|SPECIES|trifolium-repens";

    @Autowired
    MockMvc mockMvc;

    @Test
    void aSignedInNameThatIsNotValid_isCountedAndSentToLogin() throws Exception {
        mockMvc.perform(get("/journal").requestAttr(CURRENT_NATURALIST, "Patrick Way"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        assertThat(counts.violationsUnder("JournalController.list.me")).extracting(ObserverCount::level).containsOnly("warn");
    }

    @Test
    void anonymousLog_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/journal"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void journal_listsTheNaturalistsOwnEntries_andNoOneElses() throws Exception {
        mockMvc.perform(get("/journal").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("apis mellifera")))
                .andExpect(content().string(containsString("The borage afternoon")))
                .andExpect(content().string(containsString("Earlier sightings")))
                .andExpect(content().string(containsString("/plants/species")))
                .andExpect(content().string(not(containsString(DELIAS_NOTE))))
                .andExpect(content().string(not(containsString("The school visit"))));
    }

    @Test
    void sighting_showsItsConditionsBox_withTheSoilTemperatureAtTheSensorsDepth() throws Exception {
        mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("soil temperature at 10 in")))
                .andExpect(content().string(containsString("29.3")))
                .andExpect(content().string(not(containsString("No conditions recorded"))));
    }

    @Test
    void journal_timelineRowNamesItsZoneByName_notBySlug() throws Exception {
        sightHoneyBeeOn("2026-04-10T13:30");
        sightHoneyBeeOn("2026-04-11T13:30");

        String html = mockMvc.perform(get("/journal").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("Backyard").doesNotContain(">backyard<").doesNotContain("backyard</");
    }

    @Test
    void sighting_namesItsZoneByTitle_notBySlug() throws Exception {
        String html = mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("· Backyard</p>").doesNotContain("· backyard</p>");
    }

    @Test
    void sighting_withNoZone_saysNoConditionsRecorded() throws Exception {
        mockMvc.perform(post("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-01-02T10:00")
                .param("participantRef", HONEY_BEE))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get(newestSightingHref("2 Jan 2026")).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No conditions recorded")));
    }

    @Test
    void anotherNaturalistsSighting_isTheSame404AsAMissingOne_andLeaksNothing() throws Exception {
        String other = mockMvc.perform(get("/journal/sightings/" + DELIAS_SIGHTING)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString(DELIAS_NOTE))))
                .andReturn().getResponse().getContentAsString();
        String missing = mockMvc.perform(get("/journal/sightings/"
                + NamedValues.value(TestEcologyIdentifiers.NotFound.sighting))
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();

        assertThat(other).isEqualTo(missing);
    }

    @Test
    void anotherNaturalistsEntries_areTheSame404_onEveryPageAndPost() throws Exception {
        notFoundOnGet("/journal/sightings/" + DELIAS_SIGHTING);
        notFoundOnGet("/journal/sightings/" + DELIAS_SIGHTING + "/edit");
        notFoundOnGet("/journal/stakeouts/" + DELIAS_STAKEOUT);
        notFoundOnGet("/journal/stakeouts/" + DELIAS_STAKEOUT + "/edit");
        notFoundOnGet("/journal/stories/" + DELIAS_STORY);
        notFoundOnGet("/journal/stories/" + DELIAS_STORY + "/edit");
        notFoundOnPost("/journal/sightings/" + DELIAS_SIGHTING + "/delete");
        notFoundOnPost("/journal/stakeouts/" + DELIAS_STAKEOUT + "/delete");
        notFoundOnPost("/journal/stories/" + DELIAS_STORY + "/delete");
        mockMvc.perform(post("/journal/sightings/" + DELIAS_SIGHTING + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-01-02T10:00").param("participantRef", HONEY_BEE))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/journal/stakeouts/" + DELIAS_STAKEOUT + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("startedOn", "2026-01-02T10:00").param("minutes", "5").param("targetRef", BORAGE))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/journal/stories/" + DELIAS_STORY + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("title", "Mine now").param("body", "Not so."))
                .andExpect(status().isNotFound());
        // her entries are still hers
        mockMvc.perform(get("/journal/sightings/" + DELIAS_SIGHTING).requestAttr(CURRENT_NATURALIST, DELIA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/journal/stories/" + DELIAS_STORY).requestAttr(CURRENT_NATURALIST, DELIA))
                .andExpect(content().string(containsString("The school visit")));

        assertThat(counts.violations("JournalController.deleteSighting.entryFound")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
        assertThat(counts.violations("JournalController.deleteStakeout.entryFound")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
        assertThat(counts.violations("JournalController.deleteStory.entryFound")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
        assertThat(counts.violations("JournalController.correctSighting.entryFound")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
        assertThat(counts.violations("JournalController.correctStakeout.entryFound")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
        assertThat(counts.violations("JournalController.reviseStory.entryFound")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void photoUpload_toAnotherNaturalistsSighting_is404() throws Exception {
        MockMultipartFile image = new MockMultipartFile("image", "photo.jpg", "image/jpeg",
                ImageFixtures.decodableJpeg());
        mockMvc.perform(multipart("/journal/sightings/" + DELIAS_SIGHTING + "/photos").file(image)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());

        assertThat(counts.violations("JournalController.addPhoto.entryFound")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void photoUpload_onOwnSighting_storesThePhoto_andThePageShowsItFromThePhotosDomain() throws Exception {
        MockMultipartFile image = new MockMultipartFile("image", "photo.jpg", "image/jpeg",
                ImageFixtures.decodableJpeg());
        mockMvc.perform(multipart("/journal/sightings/" + BEE_ON_BORAGE + "/photos").file(image)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/journal/sightings/" + BEE_ON_BORAGE));

        String page = mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andReturn().getResponse().getContentAsString();
        Matcher tile = Pattern.compile("src=\"/photos/([0-9a-f-]{36})/tile\"").matcher(page);
        assertThat(tile.find()).as("the sighting page shows its photo's tile from /photos").isTrue();
        assertThat(page).as("and links the photo itself there").contains("href=\"/photos/" + tile.group(1) + "\"");
        assertThat(page).as("the journal serves no photo of its own")
                .doesNotContainPattern("(src|href)=\"/journal/sightings/[^\"]*/photos/[0-9a-f-]{36}(/tile)?\"");
    }

    @Test
    void photoUpload_ofSomethingThatIsNotAnImage_isRefused422_andStoresNothing() throws Exception {
        MockMultipartFile text = new MockMultipartFile("image", "notes.txt", "text/plain", "not a photo".getBytes());
        mockMvc.perform(multipart("/journal/sightings/" + BEE_ON_BORAGE + "/photos").file(text)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("Photo not added")));
    }

    @Test
    void recordSighting_withTwoPhotos_storesBothAndRedirects() throws Exception {
        String redirect = mockMvc.perform(multipart("/journal/sightings/new")
                .file(photo("one.jpg", ImageFixtures.decodableJpeg()))
                .file(photo("two.jpg", ImageFixtures.decodableJpeg()))
                .param("observedOn", "2026-02-03T10:00").param("participantRef", HONEY_BEE)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(redirect).matches("/journal/sightings/[0-9a-f-]{36}");
        String page = mockMvc.perform(get(redirect).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andReturn().getResponse().getContentAsString();
        Matcher links = Pattern.compile("src=\"(/photos/[0-9a-f-]{36})/tile\"").matcher(page);
        Set<String> photos = new HashSet<>();
        while (links.find()) {
            photos.add(links.group(1));
        }
        // the lone participant is tagged in both, so each also shows under it; the photos are still two
        assertThat(photos).hasSize(2);
    }

    @Test
    void recordSighting_withOneUnreadablePhoto_keepsTheSightingAndSaysSo() throws Exception {
        String redirect = mockMvc.perform(multipart("/journal/sightings/new")
                .file(photo("good.jpg", ImageFixtures.decodableJpeg()))
                .file(photo("bad.txt", "not a photo".getBytes()))
                .param("observedOn", "2026-02-04T10:00").param("participantRef", HONEY_BEE)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(redirect).matches("/journal/sightings/[0-9a-f-]{36}\\?skipped=1&sent=2");
        mockMvc.perform(get(redirect).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("1 of 2 photos could not be added.")));
    }

    @Test
    void recordSighting_withOneOversizedPhoto_keepsTheSightingStoresTheRestAndSaysSo() throws Exception {
        byte[] oversized = new byte[ImageUpload.MAX_BYTES + 1];
        byte[] jpeg = ImageFixtures.decodableJpeg();
        System.arraycopy(jpeg, 0, oversized, 0, jpeg.length);

        String redirect = mockMvc.perform(multipart("/journal/sightings/new")
                .file(photo("big.jpg", oversized))
                .file(photo("good.jpg", jpeg))
                .param("observedOn", "2026-02-08T10:00").param("participantRef", HONEY_BEE)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(redirect).matches("/journal/sightings/[0-9a-f-]{36}\\?skipped=1&sent=2");
        String page = mockMvc.perform(get(redirect).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("1 of 2 photos could not be added.")))
                .andReturn().getResponse().getContentAsString();
        // the lone participant is tagged in the stored photo, so its link appears twice; the photo is still one
        assertThat(Pattern.compile("src=\"/photos/[0-9a-f-]{36}/tile\"").matcher(page)
                .results().map(MatchResult::group).distinct().count()).isEqualTo(1);
    }

    @ParameterizedTest
    @MethodSource("tamperedCounts")
    void sighting_withATamperedSkippedCount_showsNoNoteAndCountsIt(String skipped, String sent) throws Exception {
        MockHttpServletRequestBuilder request = get("/journal/sightings/" + BEE_ON_BORAGE)
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("skipped", skipped);
        if (sent != null) {
            request.param("sent", sent);
        }
        mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("photos could not be added"))));

        assertThat(counts.violations()).isNotEmpty()
                .allSatisfy(count -> assertThat(count.name()).startsWith("JournalController.sighting."));
    }

    static Stream<Arguments> tamperedCounts() {
        return Stream.of(Arguments.of("x", "2"), Arguments.of("3", "2"), Arguments.of("-1", "2"),
                Arguments.of("1", null), Arguments.of("0", "2"), Arguments.of("1", "99999999999"),
                Arguments.of("+1", "2"));
    }

    @Test
    void recordSighting_withElevenPhotos_isRefusedAndStoresNothing() throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart("/journal/sightings/new")
                .param("observedOn", "2026-02-05T10:00").param("participantRef", HONEY_BEE)
                .requestAttr(CURRENT_NATURALIST, PATRICK);
        for (int n = 0; n < 11; n++) {
            request.file(photo("p" + n + ".jpg", ImageFixtures.decodableJpeg()));
        }
        mockMvc.perform(request)
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("Choose at most 10 photos.")));
        assertThat(counts.violations("JournalController.recordSighting.photosWithinCap")).hasSize(1);

        String list = mockMvc.perform(get("/journal").requestAttr(CURRENT_NATURALIST, PATRICK)).andReturn()
                .getResponse().getContentAsString();
        assertThat(list).doesNotContain("5 Feb 2026");
    }

    @Test
    void recordSighting_refused_withPhotos_asksForThemAgain() throws Exception {
        mockMvc.perform(multipart("/journal/sightings/new")
                .file(photo("one.jpg", ImageFixtures.decodableJpeg()))
                .param("observedOn", "2026-02-06T10:00")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("Add at least one organism")))
                .andExpect(content().string(containsString("Choose the photos again.")));
    }

    @Test
    void recordSighting_withNoPhotoChosen_recordsAsBefore() throws Exception {
        MockMultipartFile empty = new MockMultipartFile("photos", "", "application/octet-stream", new byte[0]);
        String redirect = mockMvc.perform(multipart("/journal/sightings/new").file(empty)
                .param("observedOn", "2026-02-07T10:00").param("participantRef", HONEY_BEE)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(redirect).matches("/journal/sightings/[0-9a-f-]{36}");
    }

    @Test
    void newForm_hasAPhotoInput_andEditForm_hasNone() throws Exception {
        mockMvc.perform(get("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(content().string(containsString("name=\"photos\"")))
                .andExpect(content().string(containsString("multipart/form-data")))
                .andExpect(content().string(not(containsString("capture"))));
        mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(content().string(not(containsString("name=\"photos\""))));
    }

    @Test
    void sightingPage_showsWhosInItCheckboxes_checkedForTaggedParticipants() throws Exception {
        String photo = uploadedPhoto(BEE_ON_BORAGE, PATRICK);
        mockMvc.perform(post(photo + "/tags").requestAttr(CURRENT_NATURALIST, PATRICK).param("shows", HONEY_BEE))
                .andExpect(status().is3xxRedirection());

        String page = mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("Who's in it").contains("action=\"" + photo + "/tags\"");
        assertThat(page).containsPattern("value=\"" + Pattern.quote(HONEY_BEE) + "\"\\s+checked");
        assertThat(page).doesNotContainPattern("value=\"" + Pattern.quote(BORAGE) + "\"\\s+checked");
        assertThat(page).contains("value=\"" + BORAGE + "\"");
    }

    @Test
    void sightingPage_listsATaggedPhotoUnderItsParticipant() throws Exception {
        String photo = uploadedPhoto(BEE_ON_BORAGE, PATRICK);
        mockMvc.perform(post(photo + "/tags").requestAttr(CURRENT_NATURALIST, PATRICK).param("shows", HONEY_BEE))
                .andExpect(status().is3xxRedirection());

        String page = mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("class=\"journal-subject-photos\"");
        assertThat(Pattern.compile("src=\"/photos/[0-9a-f-]{36}/tile\"").matcher(page).results().count())
                .as("the one photo's tile shows under the photos and under the honey bee").isEqualTo(2);
    }

    @Test
    void tagPhoto_savesTheTagsAndRedirects() throws Exception {
        String photo = uploadedPhoto(BEE_ON_BORAGE, PATRICK);

        mockMvc.perform(post(photo + "/tags").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("shows", HONEY_BEE).param("shows", BORAGE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/journal/sightings/" + BEE_ON_BORAGE));
        String both = mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andReturn().getResponse().getContentAsString();
        assertThat(both).containsPattern("value=\"" + Pattern.quote(HONEY_BEE) + "\"\\s+checked")
                .containsPattern("value=\"" + Pattern.quote(BORAGE) + "\"\\s+checked");

        mockMvc.perform(post(photo + "/tags").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().is3xxRedirection());
        String none = mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andReturn().getResponse().getContentAsString();
        assertThat(none).doesNotContainPattern("value=\"[^\"]*\"\\s+checked");
    }

    @Test
    void tagPhoto_withANonParticipant_redirectsWithTheTagsError() throws Exception {
        String photo = uploadedPhoto(BEE_ON_BORAGE, PATRICK);

        mockMvc.perform(post(photo + "/tags").requestAttr(CURRENT_NATURALIST, PATRICK).param("shows", WHITE_CLOVER))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/journal/sightings/" + BEE_ON_BORAGE + "?error=tags"));
        mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE + "?error=tags")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(content().string(containsString(
                        "Those tags could not be saved: an organism is no longer in this sighting.")));
    }

    @Test
    void tagPhoto_aStrangersPhoto_isNotFound() throws Exception {
        String hers = uploadedPhoto(DELIAS_SIGHTING, DELIA);

        mockMvc.perform(post(hers + "/tags").requestAttr(CURRENT_NATURALIST, PATRICK).param("shows", HONEY_BEE))
                .andExpect(status().isNotFound());

        assertThat(counts.violations("JournalController.tagPhoto.entryFound")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void tagPhoto_aPhotoOfAnotherSighting_isNotFound() throws Exception {
        String photo = uploadedPhoto(BEE_ON_BORAGE, PATRICK);
        String otherSighting = photo.replace("/sightings/" + BEE_ON_BORAGE + "/", "/sightings/" + SECOND_SIGHTING + "/");

        mockMvc.perform(post(otherSighting + "/tags").requestAttr(CURRENT_NATURALIST, PATRICK).param("shows", HONEY_BEE))
                .andExpect(status().isNotFound());
    }

    /** Uploads a photo to the sighting as {@code who} and returns the photo's path in the journal, as its forms post to it. */
    private String uploadedPhoto(String sighting, String who) throws Exception {
        mockMvc.perform(multipart("/journal/sightings/" + sighting + "/photos")
                .file(new MockMultipartFile("image", "photo.jpg", "image/jpeg", ImageFixtures.decodableJpeg()))
                .requestAttr(CURRENT_NATURALIST, who))
                .andExpect(status().is3xxRedirection());
        String page = mockMvc.perform(get("/journal/sightings/" + sighting).requestAttr(CURRENT_NATURALIST, who))
                .andReturn().getResponse().getContentAsString();
        Matcher link = Pattern.compile("(/journal/sightings/" + sighting + "/photos/[0-9a-f-]{36})/delete\"").matcher(page);
        assertThat(link.find()).as("the sighting page links its photo").isTrue();
        return link.group(1);
    }

    private static MockMultipartFile photo(String name, byte[] bytes) {
        return new MockMultipartFile("photos", name, "image/jpeg", bytes);
    }

    @Test
    void sightingForm_withAnUncataloguedParticipant_rendersAgainWithTheError() throws Exception {
        mockMvc.perform(post("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-01-02T10:00")
                .param("participantRef", WHITE_CLOVER))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("not in the catalogue")))
                .andExpect(content().string(containsString("trifolium repens")))
                .andExpect(content().string(containsString("2026-01-02T10:00")));

        assertThat(counts.violations("JournalController.recordSighting.participantsCatalogued")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void recordSighting_keepsALifeStageWithACommaWhole() throws Exception {
        String redirect = mockMvc.perform(post("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-01-02T10:00")
                .param("participantRef", HONEY_BEE)
                .param("participantStage", "egg, larva"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        mockMvc.perform(get(redirect).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("egg, larva")));
    }

    @Test
    void recordSighting_keepsTheRowsAlignedWhenOneIsBlank() throws Exception {
        String body = mockMvc.perform(post("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("participantRef", HONEY_BEE, BORAGE)
                .param("participantStage", "", "in flower, fading"))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("Say when you saw it.")
                .containsSubsequence(HONEY_BEE, "name=\"participantStage\" maxlength=\"40\" value=\"\"",
                        BORAGE, "value=\"in flower, fading\"");
    }

    @ParameterizedTest
    @CsvSource({
            "/journal/sightings/new, recordSighting, observedOn, Say when you saw it.",
            "/journal/stakeouts/new, recordStakeout, startedOn, Say when the stakeout began.",
            "/journal/stakeouts/new, recordStakeout, minutes, Say how many minutes you watched.",
            "/journal/stakeouts/new, recordStakeout, targetRef, Pick what you watched.",
            "/journal/stories/new, writeStory, title, Give the story a title.",
            "/journal/stories/new, writeStory, body, Write the story."})
    void anEmptyForm_isShownAgainInWords_andCountsTheFieldThatIsMissing(String page, String method, String field,
                                                                        String sentence) throws Exception {
        mockMvc.perform(post(page).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString(sentence)));

        assertThat(counts.violations("JournalController." + method + ".form." + field)).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }

    @ParameterizedTest
    @MethodSource("edits")
    void anEmptyEdit_isShownAgain_andCountsTheField(String page, String method, String field) throws Exception {
        mockMvc.perform(post(page).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isUnprocessableContent());

        assertThat(counts.violations("JournalController." + method + ".form." + field)).hasSize(1);
    }

    static Stream<Arguments> edits() {
        return Stream.of(
                Arguments.of("/journal/sightings/" + BEE_ON_BORAGE + "/edit", "correctSighting", "observedOn"),
                Arguments.of("/journal/stakeouts/" + BORAGE_BEES_STAKEOUT + "/edit", "correctStakeout", "minutes"),
                Arguments.of("/journal/stories/" + BORAGE_AFTERNOON + "/edit", "reviseStory", "title"));
    }

    @Test
    void sightingForm_withNoOrganism_saysSo() throws Exception {
        mockMvc.perform(post("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-01-02T10:00"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("Add at least one organism")));
    }

    @Test
    void sightingForm_withAnUnknownZone_rendersAgainInWords_withoutAConstraintName() throws Exception {
        String body = mockMvc.perform(post("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-01-02T10:00")
                .param("participantRef", HONEY_BEE)
                .param("zone", NamedValues.value(TestZoneIdentifiers.Zone.NotFound.id).toString()))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("not one the garden has").doesNotContain("zoneExists");
    }

    @Test
    void zoneThatIsNotAnIdIsRefusedAsUnknown() throws Exception {
        String body = mockMvc.perform(post("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-01-02T10:00")
                .param("participantRef", HONEY_BEE)
                .param("zone", "backyard"))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("That zone, or sub-zone, is not one the garden has.");
    }

    @Test
    void zoneThatIsAUuidOfAnotherVersionIsRefusedAsUnknown() throws Exception {
        String body = mockMvc.perform(post("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-01-02T10:00")
                .param("participantRef", HONEY_BEE)
                .param("zone", "123e4567-e89b-42d3-a456-426614174000"))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains("That zone, or sub-zone, is not one the garden has.");
    }

    @Test
    void recordSighting_then_editAndDelete_workEndToEnd() throws Exception {
        mockMvc.perform(post("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-04-06T13:30")
                .param("participantRef", HONEY_BEE).param("participantCount", "3").param("participantStage", "adult")
                .param("participantRef", BORAGE).param("participantCount", "").param("participantStage", "")
                .param("interactionSubject", HONEY_BEE).param("interactionKind", "NECTAR_FROM")
                .param("interactionObject", BORAGE)
                .param("zone", BACKYARD).param("notes", "bees everywhere"))
                .andExpect(status().is3xxRedirection());
        String list = mockMvc.perform(get("/journal").requestAttr(CURRENT_NATURALIST, PATRICK)).andReturn()
                .getResponse().getContentAsString();
        assertThat(list).contains("collecting nectar from borago officinalis");
        String href = newestSightingHref("6 Apr 2026, 1:30 PM");

        mockMvc.perform(get(href).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("apis mellifera")))
                .andExpect(content().string(containsString("bees everywhere")))
                .andExpect(content().string(containsString("soil temperature at 10 in")));
        mockMvc.perform(post(href + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-04-06T13:30").param("participantRef", HONEY_BEE)
                .param("notes", "just the bees"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get(href).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(content().string(containsString("just the bees")))
                .andExpect(content().string(not(containsString("bees everywhere"))));
        mockMvc.perform(post(href + "/delete").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(redirectedUrl("/journal"));
        mockMvc.perform(get(href).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());
    }

    @Test
    void recordStakeout_withNothingFound_isKept() throws Exception {
        mockMvc.perform(post("/journal/stakeouts/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("startedOn", "2026-04-06T13:30").param("minutes", "15").param("targetRef", BORAGE))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/journal").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(content().string(containsString("Watched borago officinalis for 15 minutes")))
                .andExpect(content().string(containsString("Nothing came.")));
    }

    @Test
    void recordStakeout_outsideTheDurationRange_isRefusedInWords() throws Exception {
        mockMvc.perform(post("/journal/stakeouts/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("startedOn", "2026-04-06T13:30").param("minutes", "500").param("targetRef", BORAGE))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("1 minute to 4 hours")));
    }

    @Test
    void recordStakeout_aLengthTooLongForADuration_isRefusedInWords_notAServerError() throws Exception {
        mockMvc.perform(post("/journal/stakeouts/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("startedOn", "2026-04-06T13:30").param("minutes", "999999999999999999")
                .param("targetRef", BORAGE))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("1 minute to 4 hours")));
    }

    @Test
    void stakeout_showsItsConditionsBox() throws Exception {
        mockMvc.perform(get("/journal/stakeouts/" + BORAGE_BEES_STAKEOUT).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Conditions")))
                .andExpect(content().string(containsString("soil temperature at 10 in")));
    }

    @Test
    void story_isShown_andLinksOnlyTheOwnersEntries() throws Exception {
        mockMvc.perform(get("/journal/stories/" + BORAGE_AFTERNOON).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The borage afternoon")));
        mockMvc.perform(post("/journal/stories/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("title", "A claim to someone else's day").param("body", "text")
                .param("sighting", DELIAS_SIGHTING))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("is not in your journal")));
        mockMvc.perform(post("/journal/stories/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("title", "A new story").param("body", "It was a good day.")
                .param("sighting", BEE_ON_BORAGE))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void story_linkingAnIdThatIsNotAUuidV7_isRefusedInWords_notAServerError() throws Exception {
        mockMvc.perform(post("/journal/stories/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("title", "A story").param("body", "text")
                .param("sighting", "3f2b8c1e-4d5a-4b6c-8d7e-9f0a1b2c3d4e"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("A linked sighting could not be read.")));
    }

    @Test
    void patterns_belowTheMinimum_saysTooLittleToGoOnYet() throws Exception {
        mockMvc.perform(get("/journal/patterns").param("subject", HONEY_BEE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Too little to go on yet")))
                .andExpect(content().string(containsString("Where you saw it")))
                .andExpect(content().string(containsString("While watching")))
                .andExpect(content().string(not(containsString("prefer"))));
    }

    @Test
    void patterns_withEnoughEntries_dropsTheCaveat() throws Exception {
        sightHoneyBeeOn("2026-04-10T13:30");
        sightHoneyBeeOn("2026-04-11T13:30");
        sightHoneyBeeOn("2026-04-12T13:30");
        sightHoneyBeeOn("2026-04-13T13:30");
        sightHoneyBeeOn("2026-04-14T13:30");
        mockMvc.perform(get("/journal/patterns").param("subject", HONEY_BEE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Too little to go on yet"))))
                .andExpect(content().string(containsString("backyard")));
    }

    @Test
    void patterns_forAnInteraction_andForNonsense() throws Exception {
        mockMvc.perform(get("/journal/patterns").param("subject", HONEY_BEE).param("kind", "NECTAR_FROM")
                .param("object", BORAGE).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("collecting nectar from")));
        mockMvc.perform(get("/journal/patterns").param("subject", "nonsense").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/journal/patterns").param("subject", HONEY_BEE).param("kind", "NOT_A_KIND")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());
    }

    @Test
    void participants_searchesTheCatalogue_forASignedInNaturalist() throws Exception {
        mockMvc.perform(get("/journal/participants").param("q", "apis-mellifera")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].domain").value("insects"))
                .andExpect(jsonPath("$[0].rank").value("SPECIES"))
                .andExpect(jsonPath("$[0].name").value("apis-mellifera"))
                .andExpect(jsonPath("$[0].value").value(HONEY_BEE))
                .andExpect(jsonPath("$[0].label").isString());
    }

    @Test
    void participants_withNothingToSearchFor_isEmpty_andAnonymousIs401() throws Exception {
        mockMvc.perform(get("/journal/participants").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
        mockMvc.perform(get("/journal/participants").param("q", "apis"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void forms_render() throws Exception {
        okOnGet("/journal/sightings/new");
        okOnGet("/journal/stakeouts/new");
        okOnGet("/journal/stories/new");
        okOnGet("/journal/sightings/" + BEE_ON_BORAGE + "/edit");
        okOnGet("/journal/stakeouts/" + BORAGE_BEES_STAKEOUT + "/edit");
        okOnGet("/journal/stories/" + BORAGE_AFTERNOON + "/edit");
    }

    // One helper call per statement: the select gate counts a loop of requests from one test position as one call.

    private void notFoundOnGet(String path) throws Exception {
        mockMvc.perform(get(path).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString("school"))));
    }

    private void notFoundOnPost(String path) throws Exception {
        mockMvc.perform(post(path).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());
    }

    private void okOnGet(String path) throws Exception {
        mockMvc.perform(get(path).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk());
    }

    // ---- zone stakeouts --------------------------------------------------------------------------------------

    private static final String ZONE_STAKEOUT_NEW = "/journal/stakeouts/zone/new";

    @Test
    void recordZoneStakeout_landsOnItsPage_showingWordsNameAndPlace() throws Exception {
        String href = mockMvc.perform(post(ZONE_STAKEOUT_NEW).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("watch", "zone").param("startedOn", "2026-06-01T10:00").param("minutes", "10")
                .param("zone", BACKYARD).param("notes", "quiet morning")
                .param("spottedWords", "tiny beetle, eating a leaf", "")
                .param("spottedRef", "", HONEY_BEE)
                .param("spottedTyped", "", "apis mellifera")
                .param("spottedWhere", "UNDER_A_LEAF", "")
                .param("spottedCount", "", "3"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(href).matches("/journal/stakeouts/[0-9a-f-]{36}");
        assertThat(page(href)).contains("What you saw", "tiny beetle, eating a leaf, under a leaf",
                "apis mellifera × 3", "10 minutes", "Backyard", "quiet morning", "/journal/patterns?subject=")
                .doesNotContain("under a leaf ×", "What you watched", "Nothing came");
    }

    @Test
    void recordZoneStakeout_withNothingSeen_saysThatIsWorthKnowing() throws Exception {
        String href = mockMvc.perform(post(ZONE_STAKEOUT_NEW).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("watch", "zone").param("startedOn", "2026-06-01T10:00").param("minutes", "10")
                .param("zone", BACKYARD)
                .param("spottedWords", "").param("spottedRef", "").param("spottedTyped", "")
                .param("spottedWhere", "").param("spottedCount", ""))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(page(href)).contains("Nothing came. That is worth knowing too.");
    }

    @Test
    void zoneStakeoutForm_isDrawnBlank_withOneRow() throws Exception {
        String form = page(ZONE_STAKEOUT_NEW);

        assertThat(form).contains("Watch a place", "name=\"watch\" value=\"zone\"", "value=\"10\"",
                "Look under a leaf, dig in the soil, look up into the trees.", "In your words",
                "maxlength=\"200\"", "name=\"spottedTyped\"", "Where you looked", "Under a leaf",
                "Add something you saw", "href=\"/zones/new?then=zone-stakeout\"")
                .containsPattern("name=\"spottedCount\" min=\"1\" value=\"\"");
        // the row the page opens with, and the one the script adds
        assertThat(Pattern.compile("name=\"spottedWords\"").matcher(form).results().count()).isEqualTo(2);
    }

    @Test
    void zoneStakeoutForm_preselectsAVisibleZoneFromTheQuery() throws Exception {
        assertThat(page(ZONE_STAKEOUT_NEW + "?zone=" + BACKYARD))
                .containsPattern("value=\"" + BACKYARD + "\"\\s+selected");
        assertThat(page(ZONE_STAKEOUT_NEW + "?zone=" + DELIAS_POND)).doesNotContain("Pond", DELIAS_POND);
    }

    @Test
    void zoneStakeoutForm_withNoZones_asksForOneFirst() throws Exception {
        // the garden's zones are shared with everyone, until their owner takes that back
        JournalControllerTestConfig.ECOLOGY.zoneCommand()
                .share(PATRICK_NAME, TestZoneIdentifiers.Zone.Backyard.id, ZoneSharing.PRIVATE);
        JournalControllerTestConfig.ECOLOGY.zoneCommand()
                .share(PATRICK_NAME, TestZoneIdentifiers.Zone.Box1.id, ZoneSharing.PRIVATE);
        String form = mockMvc.perform(get(ZONE_STAKEOUT_NEW).requestAttr(CURRENT_NATURALIST, "new-naturalist"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(form).contains("href=\"/zones/new?then=zone-stakeout\"", "Add a zone")
                .doesNotContain("spottedWords", "name=\"minutes\"", "action=\"" + ZONE_STAKEOUT_NEW);
    }

    @Test
    void zoneStakeoutForm_refusedWithNoZones_asksForOneFirst() throws Exception {
        JournalControllerTestConfig.ECOLOGY.zoneCommand()
                .share(PATRICK_NAME, TestZoneIdentifiers.Zone.Backyard.id, ZoneSharing.PRIVATE);
        JournalControllerTestConfig.ECOLOGY.zoneCommand()
                .share(PATRICK_NAME, TestZoneIdentifiers.Zone.Box1.id, ZoneSharing.PRIVATE);

        mockMvc.perform(post(ZONE_STAKEOUT_NEW).requestAttr(CURRENT_NATURALIST, "new-naturalist")
                .param("watch", "zone").param("startedOn", "2026-06-01T10:00").param("minutes", "10"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().string(containsString("Add a zone first, then you can watch it.")))
                .andExpect(content().string(not(containsString("conditions can"))));
    }

    @Test
    void zoneStakeoutForm_refused_keepsEveryRowAsTyped() throws Exception {
        String again = mockMvc.perform(post(ZONE_STAKEOUT_NEW).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("watch", "zone").param("startedOn", "2026-06-01T10:00").param("minutes", "25")
                .param("zone", BACKYARD)
                .param("spottedWords", "tiny beetle, eating a leaf", "")
                .param("spottedRef", "", "")
                .param("spottedTyped", "", "beetle")
                .param("spottedWhere", "IN_THE_SOIL", "")
                .param("spottedCount", "lots", "2"))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(again).contains("value=\"tiny beetle, eating a leaf\"", "value=\"beetle\"", "value=\"lots\"",
                "value=\"2\"", "value=\"25\"",
                "from the list, or put it in your own words.",
                "How many you saw must be a whole number, 1 or more, or left blank.")
                .containsPattern("value=\"IN_THE_SOIL\"\\s+selected");
        assertThat(counts.violations("JournalController.recordZoneStakeout.formReadable")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }

    @Test
    void editZoneStakeoutForm_isRefilled_andPostedUnchangedKeepsEverything() throws Exception {
        StakeoutInfo info = StakeoutInfo.ofZone(PATRICK_NAME, Instant.parse("2026-06-01T17:00:00Z"),
                Duration.ofMinutes(25), TestZoneIdentifiers.Zone.Backyard.id,
                TestZoneIdentifiers.SubZone.BackyardNorth.name, "quiet morning");
        StakeoutId id = JournalControllerTestConfig.ECOLOGY.journalCommand().stakeouts().record(PATRICK_NAME,
                Stakeout.of(info, List.of(
                        StakeoutFind.spotted(info.id(), JournalControllerTestConfig.HONEY_BEE, "small, striped",
                                LookedWhere.IN_THE_AIR, 3),
                        StakeoutFind.spotted(info.id(), null, "tiny beetle, eating a leaf",
                                LookedWhere.UNDER_A_LEAF, null))));
        Stakeout before = storedStakeout(id);
        String href = "/journal/stakeouts/" + NamedValues.value(id);

        String form = page(href + "/edit");

        assertThat(form).contains("Edit this stakeout", "action=\"" + href + "/edit\"",
                "name=\"watch\" value=\"zone\"", "name=\"spottedRef\" value=\"" + HONEY_BEE + "\"",
                "value=\"apis mellifera\"", "value=\"small, striped\"", "value=\"3\"",
                "value=\"tiny beetle, eating a leaf\"", ">quiet morning</textarea>")
                .containsPattern("value=\"IN_THE_AIR\"\\s+selected")
                .containsPattern("value=\"UNDER_A_LEAF\"\\s+selected")
                .containsPattern("value=\"" + BACKYARD + "\"\\s+selected")
                .containsPattern("value=\"backyard-north\"\\s+selected")
                .doesNotContain("Add a zone", "targetRef");
        mockMvc.perform(post(href + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                .params(filledFields(form, href + "/edit")))
                .andExpect(redirectedUrl(href));

        Stakeout after = storedStakeout(id);
        assertThat(after.info()).isEqualTo(before.info());
        assertThat(after.finds().stream().map(StakeoutFind::found))
                .containsExactlyElementsOf(before.finds().stream().map(StakeoutFind::found).toList());
    }

    /** What a browser would post from the form with that action, as the page filled it. */
    private static MultiValueMap<String, String> filledFields(String html, String action) {
        int from = html.indexOf("action=\"" + action + "\"");
        Matcher fields = Pattern.compile("<input[^>]*?name=\"(\\w+)\"[^>]*?value=\"([^\"]*)\""
                + "|<select name=\"(\\w+)\"[^>]*>(.*?)</select>"
                + "|<textarea name=\"(\\w+)\"[^>]*>(.*?)</textarea>", Pattern.DOTALL)
                .matcher(html.substring(from, html.indexOf("</form>", from)));
        Pattern selected = Pattern.compile("value=\"([^\"]*)\"\\s+selected");
        MultiValueMap<String, String> posted = new LinkedMultiValueMap<>();
        while (fields.find()) {
            if (fields.group(1) != null) {
                posted.add(fields.group(1), fields.group(2));
            } else if (fields.group(3) != null) {
                Matcher chosen = selected.matcher(fields.group(4));
                posted.add(fields.group(3), chosen.find() ? chosen.group(1) : "");
            } else {
                posted.add(fields.group(5), fields.group(6));
            }
        }
        return posted;
    }

    @Test
    void editZoneStakeout_namesAFind_andKeepsItsWordsWhole() throws Exception {
        String href = "/journal/stakeouts/" + NamedValues.value(backyardStakeout(PATRICK_NAME,
                new Seen(null, "small bee, striped", null, null)));

        mockMvc.perform(post(href + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("watch", "zone").param("startedOn", "2026-06-01T10:00").param("minutes", "10")
                .param("zone", BACKYARD)
                .param("spottedWords", "small bee, striped").param("spottedRef", HONEY_BEE)
                .param("spottedTyped", "apis mellifera").param("spottedWhere", "").param("spottedCount", ""))
                .andExpect(redirectedUrl(href));

        assertThat(page(href)).contains("apis mellifera (small bee, striped)");
    }

    @Test
    void zoneStakeout_readsInTheJournalByItsZonesName() throws Exception {
        ZoneId frontYard = JournalControllerTestConfig.ECOLOGY.zoneCommand()
                .add(PATRICK_NAME, ZoneName.of("Front Yard"), ZoneType.BORDER);
        stakeoutIn(PATRICK_NAME, frontYard, new Seen(null, "ants", LookedWhere.ON_THE_GROUND, null));

        assertThat(page("/journal")).contains("Watched Front Yard for 10 minutes", "ants, on the ground",
                "href=\"" + ZONE_STAKEOUT_NEW + "\"", "Watch a place");
    }

    @Test
    void zoneStakeout_isTitledByItsZone_onThePatternAndStoryPages() throws Exception {
        StakeoutId id = backyardStakeout(PATRICK_NAME,
                new Seen(JournalControllerTestConfig.HONEY_BEE, null, null, null));

        assertThat(page("/journal/patterns?subject=" + URLEncoder.encode(HONEY_BEE, StandardCharsets.UTF_8)))
                .contains("Watched Backyard for 10 minutes");
        assertThat(page("/journal/stories/new")).contains("Watched Backyard for 10 minutes");
        String story = mockMvc.perform(post("/journal/stories/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("title", "The yard").param("body", "Bees.")
                .param("stakeout", NamedValues.value(id).toString()))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        assertThat(page(story)).contains("Watched Backyard for 10 minutes");
    }

    @Test
    void zoneStakeoutInAZoneNoLongerShared_showsNoName_andStillSaves() throws Exception {
        JournalControllerTestConfig.ECOLOGY.zoneCommand()
                .share(DELIA_NAME, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.EVERYONE);
        String href = "/journal/stakeouts/" + NamedValues.value(
                stakeoutIn(PATRICK_NAME, TestZoneIdentifiers.Zone.DeliaPond.id));
        JournalControllerTestConfig.ECOLOGY.zoneCommand()
                .share(DELIA_NAME, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.PRIVATE);

        assertThat(page(href)).contains("A zone no longer shared with you").doesNotContain("Pond");
        assertThat(page("/journal")).contains("Watched a zone no longer shared with you for 10 minutes")
                .doesNotContain("Watched A zone", "Pond");
        assertThat(page(href + "/edit")).contains("A zone no longer shared with you").doesNotContain("Pond");
        mockMvc.perform(post(href + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("watch", "zone").param("startedOn", "2026-06-01T10:00").param("minutes", "12")
                .param("zone", DELIAS_POND))
                .andExpect(redirectedUrl(href));
        assertThat(page(href)).contains("12 minutes");
    }

    @Test
    void zoneStakeoutInAZoneTheGardenDoesNotList_isTitledAsAnUnknownZone() throws Exception {
        StakeoutInfo info = StakeoutInfo.ofZone(PATRICK_NAME, Instant.parse("2026-06-01T17:00:00Z"),
                Duration.ofMinutes(10), TestZoneIdentifiers.Zone.NotFound.id, null, null);
        database.getNamed(EcologyStakeoutInfoTestEntitySource.class).insert(info);

        assertThat(page("/journal")).contains("Watched an unknown zone for 10 minutes")
                .doesNotContain("Watched Unknown zone");
        assertThat(page("/journal/stakeouts/" + NamedValues.value(info.id()))).contains("Unknown zone");
    }

    @Test
    void theZoneForm_postedToAnOrganismsStakeout_isRefused_andChangesNothing() throws Exception {
        StakeoutId id = TestEcologyIdentifiers.Stakeouts.BorageBees.id;
        Stakeout before = storedStakeout(id);

        mockMvc.perform(post("/journal/stakeouts/" + BORAGE_BEES_STAKEOUT + "/edit")
                .requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("watch", "zone").param("startedOn", "2026-06-01T10:00").param("minutes", "10")
                .param("zone", BACKYARD))
                .andExpect(status().isUnprocessableContent());

        assertThat(storedStakeout(id)).isEqualTo(before);
    }

    @Test
    void theOrganismForm_postedToAZoneStakeout_isRefused_andChangesNothing() throws Exception {
        StakeoutId id = backyardStakeout(PATRICK_NAME, new Seen(null, "ants", null, null));
        Stakeout before = storedStakeout(id);

        mockMvc.perform(post("/journal/stakeouts/" + NamedValues.value(id) + "/edit")
                .requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("startedOn", "2026-06-01T10:00").param("minutes", "10").param("targetRef", BORAGE))
                .andExpect(status().isUnprocessableContent());

        assertThat(storedStakeout(id)).isEqualTo(before);
    }

    private Stakeout storedStakeout(StakeoutId id) {
        return JournalControllerTestConfig.ECOLOGY.journalQuery().stakeouts()
                .forNaturalistAndId(PATRICK_NAME, id).orElseThrow();
    }

    @Test
    void anotherNaturalistsZoneStakeout_is404() throws Exception {
        String href = "/journal/stakeouts/" + NamedValues.value(stakeoutIn(DELIA_NAME,
                TestZoneIdentifiers.Zone.DeliaPond.id, new Seen(null, "a newt", null, null)));

        notFoundOnGet(href);
        notFoundOnGet(href + "/edit");
        mockMvc.perform(post(href + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("watch", "zone").param("startedOn", "2026-06-01T10:00").param("minutes", "10")
                .param("zone", BACKYARD))
                .andExpect(status().isNotFound());
        notFoundOnPost(href + "/delete");
    }

    @Test
    void zoneStakeoutForm_signedOut_goesToTheLogin() throws Exception {
        mockMvc.perform(get(ZONE_STAKEOUT_NEW)).andExpect(redirectedUrl("/login"));
        mockMvc.perform(post(ZONE_STAKEOUT_NEW).param("watch", "zone")).andExpect(redirectedUrl("/login"));
        mockMvc.perform(post("/journal/stakeouts/" + BORAGE_BEES_STAKEOUT + "/edit").param("watch", "zone"))
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void zoneStakeout_isDeleted() throws Exception {
        String href = "/journal/stakeouts/" + NamedValues.value(backyardStakeout(PATRICK_NAME));

        mockMvc.perform(post(href + "/delete").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(redirectedUrl("/journal"));

        notFoundOnGet(href);
    }

    @Test
    void newStakeoutForm_isUnchanged() throws Exception {
        String form = page("/journal/stakeouts/new");

        assertThat(form).contains("Record a stakeout", "What you watched", "name=\"targetRef\"", "Add a visitor",
                "Zone (optional)", "href=\"/zones/new?then=stakeout\"")
                .doesNotContain("spotted", "name=\"watch\"")
                .doesNotContainPattern("<input type=\"search\"[^>]* name=");
    }

    private String page(String href) throws Exception {
        return mockMvc.perform(get(URI.create(href)).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** One thing spotted, for a stored zone stakeout. */
    private record Seen(EntityRef subject, String words, LookedWhere where, Integer count) {
    }

    private StakeoutId backyardStakeout(NaturalistName naturalist, Seen... seen) {
        return stakeoutIn(naturalist, TestZoneIdentifiers.Zone.Backyard.id, seen);
    }

    private StakeoutId stakeoutIn(NaturalistName naturalist, ZoneId zone, Seen... seen) {
        StakeoutInfo info = StakeoutInfo.ofZone(naturalist, Instant.parse("2026-06-01T17:00:00Z"),
                Duration.ofMinutes(10), zone, null, null);
        return JournalControllerTestConfig.ECOLOGY.journalCommand().stakeouts().record(naturalist,
                Stakeout.of(info, Stream.of(seen)
                        .map(each -> StakeoutFind.spotted(info.id(), each.subject(), each.words(), each.where(),
                                each.count()))
                        .toList()));
    }

    private void sightHoneyBeeOn(String when) throws Exception {
        mockMvc.perform(post("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", when).param("participantRef", HONEY_BEE).param("zone", BACKYARD))
                .andExpect(status().is3xxRedirection());
    }

    /** The href of the list row that shows {@code when}: the entry the test just recorded. */
    private String newestSightingHref(String when) throws Exception {
        String list = mockMvc.perform(get("/journal").requestAttr(CURRENT_NATURALIST, PATRICK)).andReturn()
                .getResponse().getContentAsString();
        Matcher row = Pattern.compile("href=\"(/journal/sightings/[0-9a-f-]{36})\"[^<]*<?[^>]*>?[^<]*"
                + Pattern.quote(when)).matcher(list);
        assertThat(row.find()).as("the list shows a sighting at " + when).isTrue();
        return row.group(1);
    }

    @Test
    void participants_aVeryLongTerm_isCutNotRefused() throws Exception {
        mockMvc.perform(get("/journal/participants").param("q", "x".repeat(5000))
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void storyPage_labelsEveryLinkedEntryByItsOwnTitle() throws Exception {
        mockMvc.perform(get("/journal/stories/" + BORAGE_AFTERNOON).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("no longer in your journal"))))
                .andExpect(content().string(not(containsString("An earlier"))));
    }

    @Test
    void anUnreadableOrNonV7Id_isTheSame404_asAMissingOne_onEveryPage() throws Exception {
        String missing = mockMvc.perform(get("/journal/sightings/"
                + NamedValues.value(TestEcologyIdentifiers.NotFound.sighting))
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();
        String unreadable = mockMvc.perform(get("/journal/sightings/not-a-uuid").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();
        String versionFour = mockMvc.perform(get("/journal/sightings/" + V4).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();

        assertThat(unreadable).isEqualTo(missing);
        assertThat(versionFour).isEqualTo(missing);
        notFoundOnGet("/journal/sightings/" + V4 + "/edit");
        notFoundOnGet("/journal/stakeouts/not-a-uuid");
        notFoundOnGet("/journal/stakeouts/" + V4 + "/edit");
        notFoundOnGet("/journal/stories/" + V4);
        notFoundOnGet("/journal/stories/not-a-uuid/edit");
        notFoundOnPost("/journal/sightings/" + V4 + "/delete");
        notFoundOnPost("/journal/stakeouts/not-a-uuid/delete");
        notFoundOnPost("/journal/stories/" + V4 + "/delete");
        notFoundOnPost("/journal/sightings/" + V4 + "/photos/" + V4 + "/delete");
    }

    @Test
    void forms_offerTheGardensZonesAsSelects_andKeepTheChosenValuesWhenShownAgain() throws Exception {
        mockMvc.perform(get("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<select name=\"zone\">")))
                .andExpect(content().string(containsString("<select name=\"subZone\">")))
                .andExpect(content().string(containsString("None")))
                .andExpect(content().string(containsString("backyard")))
                .andExpect(content().string(containsString(">Backyard</option>")))
                .andExpect(content().string(not(containsString("name=\"zone\" value"))));
        mockMvc.perform(get("/journal/stakeouts/new").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(content().string(containsString("<select name=\"zone\">")))
                .andExpect(content().string(containsString("<select name=\"subZone\">")));
        mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(content().string(containsString("<select name=\"zone\">")));
        mockMvc.perform(get("/journal/stakeouts/" + BORAGE_BEES_STAKEOUT + "/edit").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(content().string(containsString("<select name=\"subZone\">")));
        // a form refused for something else comes back with the zone and sub-zone the naturalist chose
        String again = mockMvc.perform(post("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("observedOn", "2026-01-02T10:00")
                .param("zone", BACKYARD).param("subZone", "backyard-north"))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();
        assertThat(again).containsPattern("value=\"" + BACKYARD + "\"\\s+selected")
                .containsPattern("value=\"backyard-north\"\\s+selected");
    }

    private static final String DELIAS_POND = NamedValues.value(TestZoneIdentifiers.Zone.DeliaPond.id).toString();
    private static final NaturalistName DELIA_NAME = TestEcologyIdentifiers.Naturalists.Delia.name;
    private static final NaturalistName PATRICK_NAME = TestEcologyIdentifiers.Naturalists.Patrick.name;

    /** Delia shares her pond, Patrick sights a bee there, and Delia takes the sharing back. */
    private SightingId sightingInAPondNoLongerShared() {
        JournalControllerTestConfig.ECOLOGY.zoneCommand()
                .share(DELIA_NAME, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.EVERYONE);
        SightingId id = JournalControllerTestConfig.ECOLOGY.journalCommand().sightings().record(PATRICK_NAME,
                List.of(new Participant(JournalControllerTestConfig.HONEY_BEE, null, null)), List.of(),
                Instant.parse("2026-05-01T10:00:00Z"), TestZoneIdentifiers.Zone.DeliaPond.id, null, null);
        JournalControllerTestConfig.ECOLOGY.zoneCommand()
                .share(DELIA_NAME, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.PRIVATE);
        return id;
    }

    private StakeoutId stakeoutInAPondNoLongerShared() {
        JournalControllerTestConfig.ECOLOGY.zoneCommand()
                .share(DELIA_NAME, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.EVERYONE);
        StakeoutId id = JournalControllerTestConfig.ECOLOGY.journalCommand().stakeouts().record(PATRICK_NAME,
                Stakeout.of(StakeoutInfo.of(PATRICK_NAME,
                        new Participant(JournalControllerTestConfig.BORAGE, null, null),
                        Instant.parse("2026-05-01T10:00:00Z"), Duration.ofMinutes(10),
                        TestZoneIdentifiers.Zone.DeliaPond.id, null, null, null), List.of()));
        JournalControllerTestConfig.ECOLOGY.zoneCommand()
                .share(DELIA_NAME, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.PRIVATE);
        return id;
    }

    @Test
    void newSightingForm_listsOnlyVisibleZones() throws Exception {
        mockMvc.perform(get("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">Backyard</option>")))
                .andExpect(content().string(not(containsString("Pond"))))
                .andExpect(content().string(not(containsString(DELIAS_POND))));
    }

    @Test
    void newSightingForm_preselectsAVisibleZoneFromTheQuery() throws Exception {
        String html = mockMvc.perform(get("/journal/sightings/new").param("zone", BACKYARD)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).containsPattern("value=\"" + BACKYARD + "\"\\s+selected");
    }

    @Test
    void newSightingForm_ignoresAnInvisibleZoneInTheQuery() throws Exception {
        String html = mockMvc.perform(get("/journal/sightings/new").param("zone", DELIAS_POND)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).doesNotContain("Pond").doesNotContain(DELIAS_POND).doesNotContain("not in your garden");
        assertThat(counts.violations("JournalController.newSighting.zoneParamVisible")).hasSize(1);
    }

    @Test
    void newStakeoutForm_ignoresAnUnreadableZoneInTheQuerySilently() throws Exception {
        assertNoZoneComplaint("backyard");
    }

    @Test
    void newStakeoutForm_ignoresAnUnknownZoneInTheQuerySilently() throws Exception {
        assertNoZoneComplaint(NamedValues.value(TestZoneIdentifiers.Zone.NotFound.id).toString());
    }

    private void assertNoZoneComplaint(String zone) throws Exception {
        String html = mockMvc.perform(get("/journal/stakeouts/new").param("zone", zone)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html).doesNotContain("not in your garden").doesNotContain("Unknown zone");
    }

    @Test
    void sightingInAZoneNoLongerShared_showsNoName() throws Exception {
        SightingId id = sightingInAPondNoLongerShared();

        String page = mockMvc.perform(get("/journal/sightings/" + NamedValues.value(id))
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String list = mockMvc.perform(get("/journal").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andReturn().getResponse().getContentAsString();
        String edit = mockMvc.perform(get("/journal/sightings/" + NamedValues.value(id) + "/edit")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("A zone no longer shared with you").doesNotContain("Pond");
        assertThat(list).contains("A zone no longer shared with you").doesNotContain("Pond");
        assertThat(edit).contains("A zone no longer shared with you").doesNotContain("Pond")
                .containsPattern("value=\"" + DELIAS_POND + "\"\\s+selected")
                .doesNotContain("Add a zone");
        // a share taken back is an ordinary event, counted at INFO; it is not a zone the zone domain failed to return
        assertThat(counts.violations("JournalController.sighting.zoneShared"))
                .singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo(Level.INFO.tagValue()));
        assertThat(counts.violations("JournalController.sighting.zoneListed")).isEmpty();
    }

    @Test
    void aPostNamingAnotherNaturalistsPrivateZone_isRefusedExactlyAsAMissingZoneIs() throws Exception {
        String missing = NamedValues.value(TestZoneIdentifiers.Zone.NotFound.id).toString();
        MockHttpServletResponse unknown = mockMvc.perform(post("/journal/sightings/new")
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("observedOn", "2026-01-02T10:00")
                .param("participantRef", HONEY_BEE).param("zone", missing))
                .andReturn().getResponse();
        MockHttpServletResponse hidden = mockMvc.perform(post("/journal/sightings/new")
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("observedOn", "2026-01-02T10:00")
                .param("participantRef", HONEY_BEE).param("zone", DELIAS_POND))
                .andReturn().getResponse();

        assertThat(hidden.getStatus()).isEqualTo(unknown.getStatus()).isEqualTo(422);
        assertThat(hidden.getContentAsString()).contains(JournalForms.UNKNOWN_ZONE_REFUSAL);
        assertThat(hidden.getContentAsString().replace(DELIAS_POND, "ID"))
                .isEqualTo(unknown.getContentAsString().replace(missing, "ID"));

        assertThat(counts.violations("JournalController.recordSighting.zoneKnown")).hasSize(2);
    }

    @Test
    void newSightingForm_linksToAddAZone() throws Exception {
        mockMvc.perform(get("/journal/sightings/new").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(content().string(containsString("href=\"/zones/new?then=sighting\"")));
    }

    @Test
    void newStakeoutForm_listsOnlyVisibleZones() throws Exception {
        mockMvc.perform(get("/journal/stakeouts/new").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">Backyard</option>")))
                .andExpect(content().string(not(containsString("Pond"))));
    }

    @Test
    void newStakeoutForm_preselectsAVisibleZoneFromTheQuery() throws Exception {
        String html = mockMvc.perform(get("/journal/stakeouts/new").param("zone", BACKYARD)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andReturn().getResponse().getContentAsString();

        assertThat(html).containsPattern("value=\"" + BACKYARD + "\"\\s+selected");
    }

    @Test
    void newStakeoutForm_ignoresAnInvisibleZoneInTheQuery() throws Exception {
        String html = mockMvc.perform(get("/journal/stakeouts/new").param("zone", DELIAS_POND)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).doesNotContain("Pond").doesNotContain(DELIAS_POND);
    }

    @Test
    void stakeoutInAZoneNoLongerShared_showsNoName() throws Exception {
        StakeoutId id = stakeoutInAPondNoLongerShared();

        String page = mockMvc.perform(get("/journal/stakeouts/" + NamedValues.value(id))
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String edit = mockMvc.perform(get("/journal/stakeouts/" + NamedValues.value(id) + "/edit")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("A zone no longer shared with you").doesNotContain("Pond");
        assertThat(edit).contains("A zone no longer shared with you").doesNotContain("Pond");
    }

    @Test
    void editSighting_refusedForAnotherField_keepsTheNoLongerSharedZoneLabelled() throws Exception {
        SightingId id = sightingInAPondNoLongerShared();

        String again = mockMvc.perform(post("/journal/sightings/" + NamedValues.value(id) + "/edit")
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("observedOn", "not a date")
                .param("participantRef", HONEY_BEE).param("zone", DELIAS_POND))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(again).contains("A zone no longer shared with you").doesNotContain("Pond")
                .doesNotContain("not in your garden");
    }

    @Test
    void editStakeout_refusedForAnotherField_keepsTheNoLongerSharedZoneLabelled() throws Exception {
        StakeoutId id = stakeoutInAPondNoLongerShared();

        String again = mockMvc.perform(post("/journal/stakeouts/" + NamedValues.value(id) + "/edit")
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("startedOn", "not a date")
                .param("minutes", "10").param("targetRef", BORAGE).param("zone", DELIAS_POND))
                .andExpect(status().isUnprocessableContent())
                .andReturn().getResponse().getContentAsString();

        assertThat(again).contains("A zone no longer shared with you").doesNotContain("Pond")
                .doesNotContain("not in your garden");
    }

    @Test
    void newStakeoutForm_linksToAddAZone() throws Exception {
        mockMvc.perform(get("/journal/stakeouts/new").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(content().string(containsString("href=\"/zones/new?then=stakeout\"")));
    }

    @Test
    void pattern_listsTheEntriesBehindIt_byTitle_neverByNumber() throws Exception {
        String page = mockMvc.perform(get("/journal/patterns").param("subject", HONEY_BEE)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Entries behind this")))
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("/journal/sightings/" + BEE_ON_BORAGE).doesNotContain(">#1<")
                .containsPattern(">[^<>]*apis mellifera[^<>]* · [^<>]*20\\d\\d, [^<>]*<");
    }

    @Test
    void journal_isOneNewestFirstList_acrossKindsAndPages() throws Exception {
        Set<String> expected = new HashSet<>();
        Instant start = Instant.parse("2026-06-01T10:00:00Z");
        NaturalistName patrick = NaturalistName.of(PATRICK);
        // 29 of each kind beside the fixture's own eleven of Patrick's entries: 98, which fills four pages and not five
        for (int i = 0; i < 29; i++) {
            Sighting sighting = new Sighting(SightingId.create(), patrick,
                    List.of(new Participant(JournalControllerTestConfig.BORAGE, null, null)), List.of(),
                    start.plus(Duration.ofMinutes(2L * i)), null, null, null, null, null);
            database.getNamed(EcologySightingTestEntitySource.class).insert(sighting);
            StakeoutInfo stakeout = StakeoutInfo.of(patrick, new Participant(JournalControllerTestConfig.BORAGE, null, null),
                    start.plus(Duration.ofMinutes(2L * i + 1)), Duration.ofMinutes(5), null, null, null, null);
            database.getNamed(EcologyStakeoutInfoTestEntitySource.class).insert(stakeout);
            Story story = new Story(StoryId.create(), patrick, "Story " + i, "Body.", List.of(), List.of(),
                    start.plus(Duration.ofMinutes(2L * i)).plusSeconds(30));
            database.getNamed(EcologyStoryTestEntitySource.class).insert(story);
        }
        int everything = (int) (database.getNamed(EcologySightingTestEntitySource.class).entityStream()
                .filter(each -> patrick.equals(each.observedBy())).count()
                + database.getNamed(EcologyStakeoutInfoTestEntitySource.class).entityStream()
                .filter(each -> patrick.equals(each.observedBy())).count()
                + database.getNamed(EcologyStoryTestEntitySource.class).entityStream()
                .filter(each -> patrick.equals(each.writtenBy())).count());

        String first = listPage("/journal");
        List<String> firstRows = rowsOf(first);
        List<String> firstKinds = kindsOf(first);
        // the newest minute holds a stakeout, then a story, then a sighting: interleaved, not one kind at a time
        assertThat(firstKinds.subList(0, 3)).containsExactly("stakeout", "story", "sighting");
        assertThat(firstRows).hasSize(JournalController.LIST_PAGE_SIZE);
        String second = listPage(olderLink(first));
        String third = listPage(olderLink(second));
        String fourth = listPage(olderLink(third));
        List<String> all = new ArrayList<>(firstRows);
        all.addAll(rowsOf(second));
        all.addAll(rowsOf(third));
        all.addAll(rowsOf(fourth));
        // every entry of every kind once, none repeated across a page boundary, newest page to oldest
        assertThat(all).doesNotHaveDuplicates().hasSize(everything);
        assertThat(rowsOf(second)).hasSize(JournalController.LIST_PAGE_SIZE);
        assertThat(kindsOf(second)).as("the second page interleaves the kinds too").contains("stakeout", "story",
                "sighting");
        assertThat(fourth).doesNotContain(">Older<").contains(">Newest<");
        assertThat(first).doesNotContain(">Newest<").contains(">Older<");
    }

    @Test
    void journal_withAMangledCursor_showsTheNewestPage() throws Exception {
        mockMvc.perform(get("/journal?before=yesterday&beforeId=nope").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The borage afternoon")));

        assertThat(counts.violations("JournalForms.cursor.cursorReadable")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }

    @Test
    void journal_withHalfACursor_showsTheNewestPage_andIsCounted() throws Exception {
        assertThat(listPage("/journal?before=2026-05-01T10:00:00Z")).contains("The borage afternoon");

        assertThat(counts.violations("JournalForms.cursor.bothParts")).singleElement()
                .extracting(ObserverCount::level, ObserverCount::kind).containsExactly("info", "argument");
    }

    @Test
    void journal_withACursorNoEntryHas_showsTheNewestPage_andIsCounted() throws Exception {
        // a version 4 id: every journal id is version 7
        assertThat(listPage("/journal?before=2020-05-01T10:00:00Z&beforeId=0b0e5c3a-6c0f-4c5e-9c53-0d8f6a1b2c3d"))
                .contains("The borage afternoon");

        assertThat(counts.violationsUnder("JournalController.list.before")).isNotEmpty()
                .extracting(ObserverCount::level).containsOnly("info");
    }

    @Test
    void sighting_withAnErrorNoFormSends_showsNoMessage_andIsCounted() throws Exception {
        mockMvc.perform(get("/journal/sightings/" + BEE_ON_BORAGE + "?error=made-up")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk());

        assertThat(counts.violations("JournalController.sighting.error")).singleElement()
                .extracting(ObserverCount::level, ObserverCount::kind).containsExactly("info", "argument");
    }

    @Test
    void picker_aTermTooLong_isCountedAndCut() throws Exception {
        mockMvc.perform(get("/journal/participants").param("q", "b".repeat(JournalController.PICKER_QUERY_LIMIT + 1))
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk());

        assertThat(counts.violations("JournalController.participants.q")).singleElement()
                .extracting(ObserverCount::level, ObserverCount::kind).containsExactly("info", "argument");
    }

    private String listPage(String href) throws Exception {
        return mockMvc.perform(get(URI.create(href)).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private static List<String> rowsOf(String html) {
        Matcher matcher = Pattern.compile("<li class=\"journal-row\">.*?href=\"(/journal/[a-z]+/[0-9a-f-]{36})\"",
                Pattern.DOTALL).matcher(html);
        List<String> rows = new ArrayList<>();
        while (matcher.find()) {
            rows.add(matcher.group(1));
        }
        return rows;
    }

    private static List<String> kindsOf(String html) {
        Matcher matcher = Pattern.compile("journal-kind journal-kind-([a-z]+)").matcher(html);
        List<String> kinds = new ArrayList<>();
        while (matcher.find()) {
            kinds.add(matcher.group(1));
        }
        return kinds;
    }

    private static String olderLink(String html) {
        Matcher matcher = Pattern.compile("href=\"(/journal\\?before=[^\"]+)\">Older").matcher(html);
        assertThat(matcher.find()).as("the page links an older page").isTrue();
        return matcher.group(1).replace("&amp;", "&");
    }

    @Test
    void newSightingForm_anOrganismThatNamesNothing_isCountedAndLeftOut() throws Exception {
        mockMvc.perform(get("/journal/sightings/new").param("organism", "not-an-organism")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk());

        assertThat(counts.violations("JournalController.newSighting.organism")).hasSize(1);
    }
}
