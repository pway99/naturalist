package com.naturalist.zone.console;

import com.naturalist.test.observability.ObserverCount;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.ZonePhoto;
import com.naturalist.zone.ZoneSharing;
import com.naturalist.zone.ZoneType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The zone pages as a DB-free, scan-free, security-free {@code @WebMvcTest} slice ({@link ZonesControllerTestConfig}).
 * Patrick is signed in through the {@code naturalist.currentNaturalistName} request attribute. He owns Backyard and
 * Box 1; Delia owns a private pond he must never reach.
 */
@WebMvcTest
class ZonesControllerWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ZonesControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";
    private static final NaturalistName PATRICK_NAME = NaturalistName.of("patrick-way");
    private static final NaturalistName DELIA_NAME = NaturalistName.of("delia-durrell");
    private static final String PATRICK = "patrick-way";
    private static final String BACKYARD = NamedValues.value(TestZoneIdentifiers.Zone.Backyard.id).toString();
    private static final String DELIAS_POND = NamedValues.value(TestZoneIdentifiers.Zone.DeliaPond.id).toString();

    @Autowired
    MockMvc mockMvc;

    private static ZoneInfo stored(ZoneId id) {
        return ZonesControllerTestConfig.ZONES.zoneQuery().info().getByName(id).orElseThrow();
    }

    private static ZoneInfo storedNamed(String name) {
        return ZonesControllerTestConfig.ZONES.zoneQuery().info().visibleTo(PATRICK_NAME).stream()
                .filter(info -> NamedValues.value(info.name()).equals(name))
                .findFirst()
                .orElseThrow();
    }

    private static void deliaSharesHerPondWithEveryone() {
        ZonesControllerTestConfig.ZONES.zoneCommand().share(DELIA_NAME, TestZoneIdentifiers.Zone.DeliaPond.id,
                ZoneSharing.EVERYONE);
    }

    @Test
    void aSignedInNameThatIsNotValid_isCountedAndSentToLogin() throws Exception {
        mockMvc.perform(get("/zones").requestAttr(CURRENT_NATURALIST, "Patrick Way"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        assertThat(database.counts().violationsUnder("ZonesController.list.me")).extracting(ObserverCount::level).containsOnly("warn");
    }

    @Test
    void anonymous_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/zones"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void list_showsYourZones_andZonesSharedWithEveryone_neverDeliasPond() throws Exception {
        ZonesControllerTestConfig.ZONES.zoneCommand().add(DELIA_NAME, ZoneName.of("Delia Meadow"), ZoneType.BORDER);
        ZonesControllerTestConfig.ZONES.zoneCommand().share(DELIA_NAME,
                storedNamedFor(DELIA_NAME, "Delia Meadow"), ZoneSharing.EVERYONE);

        mockMvc.perform(get("/zones").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Backyard")))
                .andExpect(content().string(containsString("Box 1")))
                .andExpect(content().string(containsString("Shared with everyone by other naturalists")))
                .andExpect(content().string(containsString("Delia Meadow")))
                .andExpect(content().string(containsString("Delia Durrell")))
                .andExpect(content().string(not(containsString("Pond"))))
                .andExpect(content().string(not(containsString(DELIAS_POND))));
    }

    private static ZoneId storedNamedFor(NaturalistName owner, String name) {
        return ZonesControllerTestConfig.ZONES.zoneQuery().info().visibleTo(owner).stream()
                .filter(info -> NamedValues.value(info.name()).equals(name))
                .findFirst()
                .orElseThrow()
                .id();
    }

    @Test
    void add_createsAPrivateZone_andRedirectsToIt() throws Exception {
        String location = mockMvc.perform(post("/zones/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Front Yard Meadow").param("type", "BORDER"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/zones/*"))
                .andReturn().getResponse().getRedirectedUrl();

        ZoneInfo added = storedNamed("Front Yard Meadow");
        assertThat(location).isEqualTo("/zones/" + NamedValues.value(added.id()));
        assertThat(added.owner()).isEqualTo(PATRICK_NAME);
        assertThat(added.sharing()).isEqualTo(ZoneSharing.PRIVATE);
        assertThat(added.type()).isEqualTo(ZoneType.BORDER);
    }

    @Test
    void add_thenSighting_redirectsToNewSightingWithTheZone() throws Exception {
        String location = mockMvc.perform(post("/zones/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Front Yard Meadow").param("type", "BORDER").param("then", "sighting"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(location).isEqualTo("/journal/sightings/new?zone="
                + NamedValues.value(storedNamed("Front Yard Meadow").id()));
    }

    @Test
    void add_thenStakeout_redirectsToNewStakeoutWithTheZone() throws Exception {
        String location = mockMvc.perform(post("/zones/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Front Yard Meadow").param("type", "BORDER").param("then", "stakeout"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(location).isEqualTo("/journal/stakeouts/new?zone="
                + NamedValues.value(storedNamed("Front Yard Meadow").id()));
    }

    @Test
    void add_thenZoneStakeout_redirectsToTheZoneStakeoutForm() throws Exception {
        String location = mockMvc.perform(post("/zones/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Front Yard Meadow").param("type", "BORDER").param("then", "zone-stakeout"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(location).isEqualTo("/journal/stakeouts/zone/new?zone="
                + NamedValues.value(storedNamed("Front Yard Meadow").id()));
    }

    @Test
    void add_thenSomewhereElse_redirectsToTheZone() throws Exception {
        String location = mockMvc.perform(post("/zones/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Front Yard Meadow").param("type", "BORDER")
                .param("then", "https://elsewhere.example/"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        assertThat(location).isEqualTo("/zones/" + NamedValues.value(storedNamed("Front Yard Meadow").id()));
    }

    @Test
    void newForm_carriesOnlyAKnownThen() throws Exception {
        mockMvc.perform(get("/zones/new").param("then", "sighting").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"then\" value=\"sighting\"")));
        mockMvc.perform(get("/zones/new").param("then", "https://elsewhere.example/")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"then\" value=\"\"")))
                .andExpect(content().string(not(containsString("elsewhere"))));
    }

    @Test
    void add_blankName_showsFormError_422() throws Exception {
        mockMvc.perform(post("/zones/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "   ").param("type", "BORDER"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString(ZoneForms.NAME_REFUSAL)));
    }

    @Test
    void add_nameYouUse_showsFormError_422() throws Exception {
        mockMvc.perform(post("/zones/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "backyard").param("type", "BORDER"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString(ZoneForms.NAME_TAKEN_REFUSAL)))
                .andExpect(content().string(containsString("value=\"backyard\"")));

        assertThat(database.counts().violations("ZonesController.add.nameFreeForOwner")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void add_unknownType_showsFormError_422() throws Exception {
        mockMvc.perform(post("/zones/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Meadow").param("type", "VOLCANO"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString(ZoneForms.TYPE_REFUSAL)));

        assertThat(database.counts().violations("ZoneForms.type.text")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void retypeAndShare_withNothingChosen_showTheFormError_422() throws Exception {
        mockMvc.perform(post("/zones/" + BACKYARD + "/type").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString(ZoneForms.TYPE_REFUSAL)));
        mockMvc.perform(post("/zones/" + BACKYARD + "/sharing").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString(ZoneForms.SHARING_REFUSAL)));

        assertThat(database.counts().violations("ZoneForms.type.text")).hasSize(1);
        assertThat(database.counts().violations("ZoneForms.sharing.text")).hasSize(1);
    }

    @Test
    void zonePage_ofYourZone_showsItsControls() throws Exception {
        mockMvc.perform(get("/zones/" + BACKYARD).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Backyard")))
                .andExpect(content().string(containsString("action=\"/zones/" + BACKYARD + "/name\"")))
                .andExpect(content().string(containsString("action=\"/zones/" + BACKYARD + "/type\"")))
                .andExpect(content().string(containsString("action=\"/zones/" + BACKYARD + "/sharing\"")));
    }

    @Test
    void zonePage_linksToWhoVisitsWhat() throws Exception {
        mockMvc.perform(get("/zones/" + BACKYARD).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/journal/zones/" + BACKYARD + "/network\"")))
                .andExpect(content().string(containsString("Who visits what")));
    }

    @Test
    void zone_linksToWatchThisZone() throws Exception {
        mockMvc.perform(get("/zones/" + BACKYARD).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/journal/stakeouts/zone/new?zone=" + BACKYARD
                        + "\"")))
                .andExpect(content().string(containsString("Watch this zone")));
    }

    @Test
    void zoneSharedByAnother_linksToWatchThisZone() throws Exception {
        deliaSharesHerPondWithEveryone();

        mockMvc.perform(get("/zones/" + DELIAS_POND).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/journal/stakeouts/zone/new?zone=" + DELIAS_POND
                        + "\"")))
                .andExpect(content().string(containsString("Watch this zone")));
    }

    @Test
    void zonePage_ofDeliasPond_is404() throws Exception {
        mockMvc.perform(get("/zones/" + DELIAS_POND).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString("Pond"))));
    }

    @Test
    void zonePage_malformedId_is404() throws Exception {
        mockMvc.perform(get("/zones/not-an-id").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());
    }

    @Test
    void zonePage_unknownId_is404() throws Exception {
        mockMvc.perform(get("/zones/" + NamedValues.value(TestZoneIdentifiers.Zone.NotFound.id)).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());
    }

    @Test
    void pondPosts_areAll404_andChangeNothing() throws Exception {
        mockMvc.perform(post("/zones/" + DELIAS_POND + "/name").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Mine now"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/zones/" + DELIAS_POND + "/type").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("type", "ORCHARD"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/zones/" + DELIAS_POND + "/sharing").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("sharing", "EVERYONE"))
                .andExpect(status().isNotFound());

        ZoneInfo pond = stored(TestZoneIdentifiers.Zone.DeliaPond.id);
        assertThat(NamedValues.value(pond.name())).isEqualTo("Pond");
        assertThat(pond.type()).isEqualTo(ZoneType.BORDER);
        assertThat(pond.sharing()).isEqualTo(ZoneSharing.PRIVATE);
    }

    @Test
    void rename_byOwner_redirects_newNameShows() throws Exception {
        mockMvc.perform(post("/zones/" + BACKYARD + "/name").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Back Garden"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/zones/" + BACKYARD));

        mockMvc.perform(get("/zones/" + BACKYARD).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<h1>Back Garden</h1>")));
    }

    @Test
    void rename_toNameYouUse_showsFormError() throws Exception {
        MockHttpServletResponse response = mockMvc.perform(post("/zones/" + BACKYARD + "/name")
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("name", "BOX 1"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString(ZoneForms.NAME_TAKEN_REFUSAL)))
                .andReturn().getResponse();

        assertThat(response.getContentAsString()).contains("value=\"BOX 1\"");
        assertThat(NamedValues.value(stored(TestZoneIdentifiers.Zone.Backyard.id).name())).isEqualTo("Backyard");

        assertThat(database.counts().violations("ZonesController.rename.nameFreeForOwner")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void rename_blankName_showsFormError() throws Exception {
        mockMvc.perform(post("/zones/" + BACKYARD + "/name").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", " "))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString(ZoneForms.NAME_REFUSAL)));
    }

    @Test
    void rename_ofSharedZoneYouDoNotOwn_is404() throws Exception {
        deliaSharesHerPondWithEveryone();

        mockMvc.perform(get("/zones/" + DELIAS_POND).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Pond")));
        mockMvc.perform(post("/zones/" + DELIAS_POND + "/name").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Mine now"))
                .andExpect(status().isNotFound());

        assertThat(NamedValues.value(stored(TestZoneIdentifiers.Zone.DeliaPond.id).name())).isEqualTo("Pond");
    }

    @Test
    void retype_byOwner_changesTheType() throws Exception {
        mockMvc.perform(post("/zones/" + BACKYARD + "/type").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("type", "ORCHARD"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/zones/" + BACKYARD));

        assertThat(stored(TestZoneIdentifiers.Zone.Backyard.id).type()).isEqualTo(ZoneType.ORCHARD);
    }

    @Test
    void sharing_everyone_thenJustMe() throws Exception {
        mockMvc.perform(post("/zones/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Front Yard Meadow").param("type", "BORDER"));
        ZoneId meadow = storedNamed("Front Yard Meadow").id();
        String path = "/zones/" + NamedValues.value(meadow);

        mockMvc.perform(post(path + "/sharing").requestAttr(CURRENT_NATURALIST, PATRICK).param("sharing", "EVERYONE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(path));
        assertThat(stored(meadow).sharing()).isEqualTo(ZoneSharing.EVERYONE);
        // everyone now sees it
        mockMvc.perform(get(path).requestAttr(CURRENT_NATURALIST, "delia-durrell"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Owned by Patrick Way")));

        mockMvc.perform(post(path + "/sharing").requestAttr(CURRENT_NATURALIST, PATRICK).param("sharing", "PRIVATE"))
                .andExpect(status().is3xxRedirection());
        assertThat(stored(meadow).sharing()).isEqualTo(ZoneSharing.PRIVATE);
        mockMvc.perform(get(path).requestAttr(CURRENT_NATURALIST, "delia-durrell"))
                .andExpect(status().isNotFound());
    }

    @Test
    void sharing_unknownLevel_showsFormError() throws Exception {
        mockMvc.perform(post("/zones/" + BACKYARD + "/sharing").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("sharing", "NATURALISTS"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString(ZoneForms.SHARING_REFUSAL)));
    }

    @Test
    void ownerControls_hiddenFromNonOwner() throws Exception {
        deliaSharesHerPondWithEveryone();

        String html = mockMvc.perform(get("/zones/" + DELIAS_POND).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("Owned by Delia Durrell");
        assertThat(html).doesNotContain("/name\"").doesNotContain("/type\"").doesNotContain("/sharing\"");
        assertThat(html).doesNotContain("Rename");
    }

    // ---- the gallery ---------------------------------------------------------------------------------------

    private static final java.time.ZoneId GARDEN = java.time.ZoneId.of("America/Los_Angeles");

    private static MockMultipartFile photo(String filename, byte[] bytes) {
        return new MockMultipartFile("photos", filename, "image/jpeg", bytes);
    }

    private static MockMultipartFile jpeg(String filename) {
        return photo(filename, ImageFixtures.decodableJpeg());
    }

    private static MockMultipartHttpServletRequestBuilder withPhotos(String path, MockMultipartFile... files) {
        MockMultipartHttpServletRequestBuilder request = multipart(path);
        for (MockMultipartFile file : files) {
            request.file(file);
        }
        return request;
    }

    private static List<ZonePhoto> galleryOf(ZoneId zone) {
        return new ArrayList<>(ZonesControllerTestConfig.ZONES.zoneQuery().photos().forZone(zone).stream().toList());
    }

    private static void deliaPhotographsHerPond() {
        ZonesControllerTestConfig.ZONES.zoneCommand().photos().addAll(DELIA_NAME, TestZoneIdentifiers.Zone.DeliaPond.id,
                LocalDate.of(2026, 5, 1), List.of(ImageUpload.of(ImageFixtures.decodableJpeg())));
    }

    @Test
    void add_withPhotos_storesThem_galleryShowsThemUnderTakenOn() throws Exception {
        String location = mockMvc.perform(withPhotos("/zones/new", jpeg("one.jpg"), jpeg("two.jpg"))
                .requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Front Yard Meadow").param("type", "BORDER").param("takenOn", "2026-05-01"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        ZoneId meadow = storedNamed("Front Yard Meadow").id();
        assertThat(location).isEqualTo("/zones/" + NamedValues.value(meadow));
        assertThat(galleryOf(meadow)).hasSize(2).allSatisfy(each -> assertThat(each.takenOn())
                .isEqualTo(LocalDate.of(2026, 5, 1)));
        String page = mockMvc.perform(get(location).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("datetime=\"2026-05-01\"")))
                .andExpect(content().string(containsString("data-photo-view")))
                .andReturn().getResponse().getContentAsString();
        // the photo itself is served by the photos domain, to its owner alone
        String stored = "/photos/" + NamedValues.value(galleryOf(meadow).get(0).photo());
        assertThat(page).contains("src=\"" + stored + "/tile\"").contains("href=\"" + stored + "\"");
        assertThat(page).doesNotContainPattern("(src|href)=\"/zones/[^\"]*/photos/[0-9a-f-]{36}(/tile)?\"");
    }

    @Test
    void gallery_groupsByTakenOn_newestDayFirst() throws Exception {
        mockMvc.perform(withPhotos("/zones/" + BACKYARD + "/photos", jpeg("a.jpg"))
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("takenOn", "2026-06-10"))
                .andExpect(status().is3xxRedirection());

        String page = mockMvc.perform(get("/zones/" + BACKYARD).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // the seeded Backyard photos are from 2026-04-02 and 2026-05-14 (two); the new day comes first
        assertThat(page.indexOf("datetime=\"2026-06-10\"")).isPositive()
                .isLessThan(page.indexOf("datetime=\"2026-05-14\""));
        assertThat(page.indexOf("datetime=\"2026-05-14\""))
                .isLessThan(page.indexOf("datetime=\"2026-04-02\""));
        assertThat(page.split("datetime=\"2026-05-14\"", -1)).hasSize(2);
    }

    @Test
    void add_withPhotosThatAllFail_keepsTheZone_andReportsSkipped() throws Exception {
        String location = mockMvc.perform(withPhotos("/zones/new", photo("a.txt", "not a photo".getBytes()),
                photo("b.txt", "also not a photo".getBytes()))
                .requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Front Yard Meadow").param("type", "BORDER"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        ZoneId meadow = storedNamed("Front Yard Meadow").id();
        assertThat(location).isEqualTo("/zones/" + NamedValues.value(meadow) + "?skipped=2&sent=2");
        assertThat(galleryOf(meadow)).isEmpty();
        mockMvc.perform(get(location).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2 of 2 photos could not be added")));
    }

    @Test
    void skippedNote_withTamperedCounts_isNotShown() throws Exception {
        mockMvc.perform(get("/zones/" + BACKYARD + "?skipped=9&sent=2").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("could not be added"))));
        mockMvc.perform(get("/zones/" + BACKYARD + "?skipped=abc&sent=2").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("could not be added"))));
    }

    @Test
    void add_moreThanTenPhotos_showsFormError() throws Exception {
        MockMultipartFile[] eleven = new MockMultipartFile[11];
        for (int n = 0; n < eleven.length; n++) {
            eleven[n] = jpeg("p" + n + ".jpg");
        }

        mockMvc.perform(withPhotos("/zones/new", eleven).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Front Yard Meadow").param("type", "BORDER"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString("Choose at most 10 photos.")))
                .andExpect(content().string(containsString("value=\"Front Yard Meadow\"")));

        assertThat(ZonesControllerTestConfig.ZONES.zoneQuery().info().visibleTo(PATRICK_NAME).stream()
                .filter(info -> NamedValues.value(info.name()).equals("Front Yard Meadow"))).isEmpty();
    }

    @Test
    void takenOn_inTheFuture_showsFormError() throws Exception {
        String tomorrow = LocalDate.now(GARDEN).plusDays(1).toString();

        mockMvc.perform(withPhotos("/zones/new", jpeg("one.jpg")).requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Front Yard Meadow").param("type", "BORDER").param("takenOn", tomorrow))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString(ZoneForms.TAKEN_ON_REFUSAL)));
        mockMvc.perform(withPhotos("/zones/" + BACKYARD + "/photos", jpeg("one.jpg"))
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("takenOn", tomorrow))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString(ZoneForms.TAKEN_ON_REFUSAL)));

        assertThat(galleryOf(TestZoneIdentifiers.Zone.Backyard.id)).hasSize(3);
    }

    @Test
    void takenOn_unreadable_showsFormError() throws Exception {
        mockMvc.perform(withPhotos("/zones/" + BACKYARD + "/photos", jpeg("one.jpg"))
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("takenOn", "last tuesday"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString(ZoneForms.TAKEN_ON_REFUSAL)));
    }

    @Test
    void takenOn_blank_meansToday() throws Exception {
        LocalDate before = LocalDate.now(GARDEN);
        mockMvc.perform(withPhotos("/zones/" + BACKYARD + "/photos", jpeg("one.jpg"))
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("takenOn", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/zones/" + BACKYARD));
        LocalDate after = LocalDate.now(GARDEN);

        LocalDate taken = galleryOf(TestZoneIdentifiers.Zone.Backyard.id).get(0).takenOn();
        assertThat(taken).isBetween(before, after);
    }

    @Test
    void addPhotos_toDeliasPond_is404_andStoresNothing() throws Exception {
        mockMvc.perform(withPhotos("/zones/" + DELIAS_POND + "/photos", jpeg("one.jpg"))
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("takenOn", "2026-05-01"))
                .andExpect(status().isNotFound());

        assertThat(galleryOf(TestZoneIdentifiers.Zone.DeliaPond.id)).isEmpty();
    }

    @Test
    void addPhotos_toASharedZoneYouDoNotOwn_is404() throws Exception {
        deliaSharesHerPondWithEveryone();

        mockMvc.perform(withPhotos("/zones/" + DELIAS_POND + "/photos", jpeg("one.jpg"))
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("takenOn", "2026-05-01"))
                .andExpect(status().isNotFound());

        assertThat(galleryOf(TestZoneIdentifiers.Zone.DeliaPond.id)).isEmpty();
    }

    @Test
    void addPhotos_withNoneChosen_showsFormError() throws Exception {
        mockMvc.perform(withPhotos("/zones/" + BACKYARD + "/photos")
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("takenOn", "2026-05-01"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString("Choose at least one photo.")));
    }

    @Test
    void ownerSeesTheUploadForm_aVisitorDoesNot() throws Exception {
        deliaSharesHerPondWithEveryone();
        deliaPhotographsHerPond();

        mockMvc.perform(get("/zones/" + BACKYARD).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(content().string(containsString("action=\"/zones/" + BACKYARD + "/photos\"")))
                .andExpect(content().string(containsString("enctype=\"multipart/form-data\"")));
        String visitor = mockMvc.perform(get("/zones/" + DELIAS_POND).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(visitor).contains("/tile").contains("data-photo-view");
        assertThat(visitor).doesNotContain("/photos\"").doesNotContain("/delete");
    }

    @Test
    void removePhoto_byOwner() throws Exception {
        mockMvc.perform(withPhotos("/zones/" + BACKYARD + "/photos", jpeg("one.jpg"))
                .requestAttr(CURRENT_NATURALIST, PATRICK).param("takenOn", "2026-07-01"));
        ZonePhoto added = galleryOf(TestZoneIdentifiers.Zone.Backyard.id).get(0);

        mockMvc.perform(post("/zones/" + BACKYARD + "/photos/" + NamedValues.value(added.id()) + "/delete")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/zones/" + BACKYARD));

        assertThat(galleryOf(TestZoneIdentifiers.Zone.Backyard.id)).extracting(ZonePhoto::id)
                .doesNotContain(added.id());
    }

    @Test
    void removePhoto_byNonOwner_is404() throws Exception {
        deliaSharesHerPondWithEveryone();
        deliaPhotographsHerPond();
        ZonePhoto photo = galleryOf(TestZoneIdentifiers.Zone.DeliaPond.id).get(0);

        mockMvc.perform(post("/zones/" + DELIAS_POND + "/photos/" + NamedValues.value(photo.id()) + "/delete")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());

        assertThat(galleryOf(TestZoneIdentifiers.Zone.DeliaPond.id)).extracting(ZonePhoto::id).contains(photo.id());
    }

    @Test
    void add_withSkippedPhotos_andThenSighting_keepsTheNote_andOffersTheWayOn() throws Exception {
        String location = mockMvc.perform(withPhotos("/zones/new", photo("a.txt", "not a photo".getBytes()))
                .requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Front Yard Meadow").param("type", "BORDER").param("then", "sighting"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        String id = NamedValues.value(storedNamed("Front Yard Meadow").id()).toString();
        assertThat(location).isEqualTo("/zones/" + id + "?skipped=1&sent=1&then=sighting");
        mockMvc.perform(get(location).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("1 of 1 photos could not be added")))
                .andExpect(content().string(containsString("href=\"/journal/sightings/new?zone=" + id + "\"")))
                .andExpect(content().string(containsString("Record a sighting here")));
        mockMvc.perform(get("/zones/" + id + "?then=stakeout").requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(content().string(containsString("href=\"/journal/stakeouts/new?zone=" + id + "\"")))
                .andExpect(content().string(containsString("Record a stakeout here")));
    }

    @Test
    void add_withSkippedPhotos_andThenZoneStakeout_offersToWatchTheZoneOnce() throws Exception {
        String location = mockMvc.perform(withPhotos("/zones/new", photo("a.txt", "not a photo".getBytes()))
                .requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Front Yard Meadow").param("type", "BORDER").param("then", "zone-stakeout"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();

        String id = NamedValues.value(storedNamed("Front Yard Meadow").id()).toString();
        assertThat(location).isEqualTo("/zones/" + id + "?skipped=1&sent=1&then=zone-stakeout");
        String page = mockMvc.perform(get(location).requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(page).containsOnlyOnce("href=\"/journal/stakeouts/zone/new?zone=" + id + "\"")
                .containsOnlyOnce("Watch this zone");
    }

    @Test
    void zonePage_withAnUnknownThen_offersNoWayOn() throws Exception {
        mockMvc.perform(get("/zones/" + BACKYARD + "?then=https://elsewhere.example/")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("elsewhere"))))
                .andExpect(content().string(not(containsString("Record a sighting here"))));
    }

    @Test
    void removePhoto_onDeliasPrivatePond_is404_andThePhotoStays() throws Exception {
        deliaPhotographsHerPond();
        ZonePhoto photo = galleryOf(TestZoneIdentifiers.Zone.DeliaPond.id).get(0);

        mockMvc.perform(post("/zones/" + DELIAS_POND + "/photos/" + NamedValues.value(photo.id()) + "/delete")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());

        assertThat(galleryOf(TestZoneIdentifiers.Zone.DeliaPond.id)).extracting(ZonePhoto::id).contains(photo.id());
    }

    @Test
    void removePhoto_ofAnotherZonesPhoto_is404() throws Exception {
        ZonePhoto seeded = galleryOf(TestZoneIdentifiers.Zone.Backyard.id).get(0);
        String boxOne = NamedValues.value(TestZoneIdentifiers.Zone.Box1.id).toString();

        mockMvc.perform(post("/zones/" + boxOne + "/photos/" + NamedValues.value(seeded.id()) + "/delete")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());

        assertThat(galleryOf(TestZoneIdentifiers.Zone.Backyard.id)).extracting(ZonePhoto::id).contains(seeded.id());

        assertThat(database.counts().violations("ZonesController.removePhoto.ownedByCaller")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void anonymousPost_redirectsToLogin() throws Exception {
        mockMvc.perform(post("/zones/" + BACKYARD + "/name").param("name", "x"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }
}
