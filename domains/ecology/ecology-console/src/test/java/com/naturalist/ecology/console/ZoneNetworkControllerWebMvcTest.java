package com.naturalist.ecology.console;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.EcologySightingTestEntitySource;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A zone's plant–visitor network as a DB-free, security-free {@code @WebMvcTest} slice
 * ({@link JournalControllerTestConfig}). Box 1 holds Patrick's two honey bee and borage sightings and a lone
 * swallowtail, and Delia's one honey bee and borage sighting; each sees only their own.
 */
@WebMvcTest
class ZoneNetworkControllerWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = JournalControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";
    private static final String PATRICK = "patrick-way";
    private static final String DELIA = "delia-durrell";
    private static final String BOX_1 = NamedValues.value(TestZoneIdentifiers.Zone.Box1.id).toString();
    private static final String BACKYARD = NamedValues.value(TestZoneIdentifiers.Zone.Backyard.id).toString();
    private static final String DELIA_POND = NamedValues.value(TestZoneIdentifiers.Zone.DeliaPond.id).toString();
    private static final String NO_ZONE = NamedValues.value(TestZoneIdentifiers.Zone.NotFound.id).toString();
    private static final String NETWORK = "/journal/zones/" + BOX_1 + "/network";
    private static final String PATRICKS_FIRST = "026ec000-0005-7000-8000-ec0100000005";
    private static final String PATRICKS_SECOND = "026ec000-0006-7000-8000-ec0100000006";
    private static final String DELIAS_IN_BOX_1 = "026ec000-0008-7000-8000-ec0100000008";

    /** A domain the network draws in "also recorded" only. */
    private record Soil(String value) implements DomainId {
    }

    private static final class SoilName extends EntityName {

        SoilName(String value) {
            super(value);
        }

        @Override
        protected int maxLength() {
            return 100;
        }
    }

    @Autowired
    MockMvc mockMvc;

    @Test
    void signedOut_redirectsToLogin() throws Exception {
        mockMvc.perform(get(NETWORK))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void zoneNotVisible_404() throws Exception {
        String html = page("/journal/zones/" + DELIA_POND + "/network", PATRICK, 404);

        assertThat(html).doesNotContain("Pond");
    }

    @Test
    void unknownZone_404() throws Exception {
        page("/journal/zones/" + NO_ZONE + "/network", PATRICK, 404);
        page("/journal/zones/not-a-zone/network", PATRICK, 404);
    }

    @Test
    void ownZone_rendersPlantsVisitorsAndTextList() throws Exception {
        String html = page(NETWORK, PATRICK, 200);

        assertThat(html)
                .contains("Box 1")
                .contains("id=\"zone-network-data\"")
                .contains("/js/zone-network.js")
                .contains("Borage").contains("Western honey bee").contains("Pipevine swallowtail")
                .contains("seen together in 2 sightings")
                .contains("collecting nectar from 1")
                .contains("network/pair?first=insects%2Fapis-mellifera&amp;second=plants%2Fborago-officinalis")
                .contains("adult drinks nectar")
                .contains("Not seen here yet").contains("California pipevine")
                .doesNotContain("prefer").doesNotContain("relationship");
    }

    @Test
    void sharedZone_showsOnlyViewersSightings() throws Exception {
        String html = page(NETWORK, DELIA, 200);

        assertThat(html).contains("seen together in 1 sighting<")
                .doesNotContain("2 sightings")
                .doesNotContain("Pipevine swallowtail");
    }

    @Test
    void pair_listsKindsSightingsAndCatalogue() throws Exception {
        String html = mockMvc.perform(get(NETWORK + "/pair")
                .param("first", "plants/borago-officinalis").param("second", "insects/apis-mellifera")
                .header("HX-Request", "true")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html)
                .doesNotContain("<html")
                .contains("collecting nectar from").contains("collecting pollen from").contains("visiting")
                .contains("/journal/sightings/" + PATRICKS_FIRST).contains("/journal/sightings/" + PATRICKS_SECOND)
                .contains("10 Mar 2026").contains("17 Mar 2026")
                .doesNotContain(DELIAS_IN_BOX_1)
                .contains("Catalogue").contains("adult drinks nectar")
                .contains(JournalControllerTestConfig.BEE_POLLINATES_BORAGE.elementary())
                .doesNotContain(JournalControllerTestConfig.BEE_POLLINATES_BORAGE.university());
    }

    @Test
    void pair_withoutHtmx_isAWholePage() throws Exception {
        String html = mockMvc.perform(get(NETWORK + "/pair")
                .param("first", "insects/apis-mellifera").param("second", "plants/borago-officinalis")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("<html").contains("/journal/sightings/" + PATRICKS_FIRST).contains(NETWORK);
    }

    @Test
    void pair_malformedRef_404() throws Exception {
        pair("nonsense", "plants/borago-officinalis", 404);
        pair("insects/no-such-bee", "plants/borago-officinalis", 404);
        pair("insects/apis-mellifera", "insects/apis-mellifera", 404);
        mockMvc.perform(get("/journal/zones/" + DELIA_POND + "/network/pair")
                .param("first", "insects/apis-mellifera").param("second", "plants/borago-officinalis")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isNotFound());
    }

    @Test
    void emptyZone_invitesASighting() throws Exception {
        String html = page("/journal/zones/" + BACKYARD + "/network", DELIA, 200);

        assertThat(html).contains("/journal/sightings/new?zone=" + BACKYARD)
                .doesNotContain("id=\"zone-network-data\"");
    }

    @Test
    void truncated_offersShowAll() throws Exception {
        List<Participant> plants = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            plants.add(new Participant(new EntityRef(new PlantsDomain(), PlantSpeciesName.of("meadow-plant-" + (char) ('a' + i))),
                    null, null));
        }
        database.getNamed(EcologySightingTestEntitySource.class).insert(new Sighting(SightingId.create(),
                NaturalistName.of(PATRICK), plants, List.of(), Instant.parse("2026-05-01T17:00:00Z"),
                TestZoneIdentifiers.Zone.Box1.id, null, null, null, null));

        String capped = page(NETWORK, PATRICK, 200);
        String all = page(NETWORK + "?all=true", PATRICK, 200);

        assertThat(capped).contains("Show all 24").contains(NETWORK + "?all=true");
        assertThat(all).doesNotContain("Show all");
    }

    /** Only "also recorded" participants: their list shows, and the page ships no drawing and no toggle for it. */
    @Test
    void onlyAlsoRecorded_listsThem_drawsNothing() throws Exception {
        record(DELIA, TestZoneIdentifiers.Zone.Backyard.id,
                List.of(new Participant(new EntityRef(new Soil("soil"), new SoilName("sandy-loam")), null, null)));

        String html = page("/journal/zones/" + BACKYARD + "/network", DELIA, 200);

        assertThat(html).contains("Also recorded").contains("Sandy loam")
                .doesNotContain("You have not recorded a sighting")
                .doesNotContain("id=\"zone-network-data\"")
                .doesNotContain("id=\"zone-network\"")
                .doesNotContain("zone-network-catalogue")
                .doesNotContain("/js/zone-network.js");
    }

    /** The catalogue toggle is a pressed button whose label never changes, so it is not announced "Show… pressed". */
    @Test
    void catalogueToggle_pressedWithOneLabel() throws Exception {
        String html = page(NETWORK, PATRICK, 200);

        assertThat(html).contains("id=\"zone-network-catalogue\"").contains("aria-pressed=\"true\"")
                .contains("catalogue's lines</button>")
                .doesNotContain("Hide the").doesNotContain("Show the catalogue");
    }

    /** Only an entry the home graph can centre on links there; one no domain describes is listed without a link. */
    @Test
    void onlyFocusableEntries_linkToTheGraph() throws Exception {
        record(PATRICK, TestZoneIdentifiers.Zone.Box1.id, List.of(new Participant(
                new EntityRef(new PlantsDomain(), PlantSpeciesName.of("uncatalogued-sedge")), null, null)));

        String html = page(NETWORK, PATRICK, 200);

        assertThat(html).contains("/?focus=plants/borago-officinalis&zone=" + BOX_1)
                .contains("Uncatalogued sedge")
                .doesNotContain("/?focus=plants/uncatalogued-sedge")
                .contains("\"focusable\":true").contains("\"focusable\":false");
    }

    @Test
    void showAll_notABoolean_400() throws Exception {
        page(NETWORK + "?all=banana", PATRICK, 400);
    }

    /** The viewer's name is the app's own value: one that breaks its rules is a fault, never read with. */
    @Test
    void viewerNameInvalid_refused() {
        assertThatThrownBy(() -> mockMvc.perform(get(NETWORK).requestAttr(CURRENT_NATURALIST, "Not A Name!")))
                .hasRootCauseInstanceOf(InvariantViolationException.class);
    }

    private void record(String naturalist, ZoneId zone, List<Participant> participants) {
        database.getNamed(EcologySightingTestEntitySource.class).insert(new Sighting(SightingId.create(),
                NaturalistName.of(naturalist), participants, List.of(), Instant.parse("2026-05-01T17:00:00Z"),
                zone, null, null, null, null));
    }

    private String page(String url, String viewer, int status) throws Exception {
        return mockMvc.perform(get(url).requestAttr(CURRENT_NATURALIST, viewer))
                .andExpect(status().is(status))
                .andReturn().getResponse().getContentAsString();
    }

    private void pair(String first, String second, int status) throws Exception {
        mockMvc.perform(get(NETWORK + "/pair").param("first", first).param("second", second)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().is(status));
    }

    @Test
    void pair_anHtmxHeaderHtmxNeverSends_isCountedAndAnsweredWithTheWholePage() throws Exception {
        String html = mockMvc.perform(get(NETWORK + "/pair")
                .param("first", "plants/borago-officinalis").param("second", "insects/apis-mellifera")
                .header("HX-Request", "yes")
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("<html");
        assertThat(database.counts().violations("ZoneNetworkController.pair.htmx")).hasSize(1);
    }
}
