package com.naturalist.zone.console;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneInfo;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.ZoneSharing;
import com.naturalist.zone.ZoneType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
                .andExpect(content().string(containsString("Shared with you")))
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
    }

    @Test
    void add_unknownType_showsFormError_422() throws Exception {
        mockMvc.perform(post("/zones/new").requestAttr(CURRENT_NATURALIST, PATRICK)
                .param("name", "Meadow").param("type", "VOLCANO"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(containsString(ZoneForms.TYPE_REFUSAL)));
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

    @Test
    void anonymousPost_redirectsToLogin() throws Exception {
        mockMvc.perform(post("/zones/" + BACKYARD + "/name").param("name", "x"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }
}
