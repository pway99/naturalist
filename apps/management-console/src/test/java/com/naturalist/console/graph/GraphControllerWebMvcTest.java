package com.naturalist.console.graph;

import com.naturalist.catalog.GraphFocus;
import com.naturalist.console.auth.NaturalistPrincipal;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.zone.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The public {@code /graph} endpoint: the one-hop neighbourhood of an insect, plant or compound as JSON. */
@SpringBootTest
class GraphControllerWebMvcTest {

    /** Patrick's fixture zones, both shared with everyone, and Delia's pond, private to her. */
    private static final String BACKYARD = "019b1beb-d900-7886-8348-4914a9e51501";
    private static final String BOX_1 = "019b1beb-d901-7ad3-b8dc-75b4353ceaf1";
    private static final String DELIAS_POND = "019b1beb-d903-7c4a-9f21-6b0e3d5a7c12";

    private static final String SWALLOWTAIL = "insects/battus-philenor";
    private static final String PIPEVINE = "plants/aristolochia-californica";
    private static final String HONEY_BEE = "insects/apis-mellifera";
    private static final String BORAGE = "plants/borago-officinalis";

    @Autowired
    WebApplicationContext context;

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Autowired
    ZoneScopedGraphQuery zoneScoped;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void graph_swallowtail_anonymous_returnsPipevineAndAcids() throws Exception {
        MvcResult result = mockMvc.perform(get("/graph").param("focus", "insects/battus-philenor"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.focus").value("insects/battus-philenor"))
                .andExpect(jsonPath("$.nodes[0].id").value("insects/battus-philenor"))
                .andExpect(jsonPath("$.nodes[0].kind").value("insect"))
                .andExpect(jsonPath("$.nodes[0].focusable").value(true))
                .andExpect(jsonPath("$.nodes[0].known").value(true))
                .andExpect(jsonPath("$.nodes[0].url").value("/insects/battus-philenor"))
                .andExpect(jsonPath("$.nodes[0].description.preschool").isNotEmpty())
                .andExpect(jsonPath("$.nodes[0].description.elementary").isNotEmpty())
                .andExpect(jsonPath("$.nodes[0].description.secondary").isNotEmpty())
                .andExpect(jsonPath("$.nodes[0].description.university").isNotEmpty())
                .andExpect(jsonPath("$.nodes[*].kind", hasItem("plant")))
                .andExpect(jsonPath("$.nodes[*].kind", hasItem("compound")))
                .andExpect(jsonPath("$.links[*].label", hasItem("larva eats")))
                .andExpect(jsonPath("$.links[*].label", hasItem("stores as armour")))
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).contains("aristolochic");
    }

    @Test
    void graph_unknownFocus_is404() throws Exception {
        mockMvc.perform(get("/graph").param("focus", "insects/not-a-real-insect"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/graph").param("focus", "nope"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/graph").param("focus", "plants/"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/graph"))
                .andExpect(status().isNotFound());
    }

    @Test
    void graph_malformedFocus_isRefusedAsGivenWith404() throws Exception {
        mockMvc.perform(get("/graph").param("focus", "insects/" + "a".repeat(GraphFocus.MAX_LENGTH)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/graph").param("focus", "Insects/Battus-Philenor"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/graph").param("focus", "insects/battus-philenor/extra"))
                .andExpect(status().isNotFound());
    }

    @Test
    void graph_familyFocus_is404() throws Exception {
        mockMvc.perform(get("/graph").param("focus", "insects/syrphidae"))
                .andExpect(status().isNotFound());
    }

    @Test
    void graph_unknownNectarPlant_isKnownFalseWithoutUrl() throws Exception {
        // A swallowtail's adult drinks nectar from plants the catalog may not describe: those still draw.
        mockMvc.perform(get("/graph").param("focus", "insects/battus-philenor"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[?(@.known == false)]").exists())
                .andExpect(jsonPath("$.nodes[?(@.known == false)].url", hasItem(nullValue())))
                .andExpect(jsonPath("$.nodes[?(@.known == false && @.id == 'plants/aesculus-californica')].kind")
                        .value(hasItem("plant")))
                .andExpect(jsonPath("$.nodes[?(@.id == 'plants/aesculus-californica')].label")
                        .value(hasItem("Aesculus californica")))
                .andExpect(jsonPath("$.nodes", hasSize(org.hamcrest.Matchers.greaterThan(3))));
    }

    @Test
    void graph_uncataloguedNectarPlantFocus_centresOnIt() throws Exception {
        // a node not catalogued yet is still somewhere to go: the graph centres on it, drawn from the links to it
        mockMvc.perform(get("/graph").param("focus", "plants/aesculus-californica"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.focus").value("plants/aesculus-californica"))
                .andExpect(jsonPath("$.nodes[0].id").value("plants/aesculus-californica"))
                .andExpect(jsonPath("$.nodes[0].known").value(false))
                .andExpect(jsonPath("$.nodes[0].focusable").value(true))
                .andExpect(jsonPath("$.links[?(@.from == 'insects/battus-philenor' && @.to == 'plants/aesculus-californica')].label")
                        .value(hasItem("adult drinks nectar")));
    }

    @Test
    void graph_uncataloguedSlugNoLinkTouches_is404() throws Exception {
        mockMvc.perform(get("/graph").param("focus", "plants/no-such-plant"))
                .andExpect(status().isNotFound());
    }

    @Test
    void graph_zoneForVisitor_ignored_sameJsonAsWithout() throws Exception {
        String without = json(get("/graph").param("focus", SWALLOWTAIL));
        String with = json(get("/graph").param("focus", SWALLOWTAIL).param("zone", BACKYARD));

        assertThat(with).isEqualTo(without).doesNotContain("seenHere").doesNotContain("\"zone\"");
    }

    @Test
    void graph_zoneNotVisible_ignored() throws Exception {
        String without = json(get("/graph").param("focus", SWALLOWTAIL).with(authentication(patrick())));
        String with = json(get("/graph").param("focus", SWALLOWTAIL).param("zone", DELIAS_POND)
                .with(authentication(patrick())));

        assertThat(with).isEqualTo(without).doesNotContain("seenHere");
    }

    @Test
    void graph_zoneMalformed_ignored() throws Exception {
        String without = json(get("/graph").param("focus", SWALLOWTAIL).with(authentication(patrick())));
        for (String bad : new String[]{"not-a-zone", "", "019b1beb-d900-4886-8348-4914a9e51501"}) {
            String with = json(get("/graph").param("focus", SWALLOWTAIL).param("zone", bad)
                    .with(authentication(patrick())));
            assertThat(with).as(bad).isEqualTo(without);
        }
    }

    @Test
    void graph_zoneGarbage_countedWhereItArrives_answersThePublicGraph() throws Exception {
        String without = json(get("/graph").param("focus", SWALLOWTAIL).with(authentication(patrick())));
        String with = json(get("/graph").param("focus", SWALLOWTAIL).param("zone", "garbage")
                .with(authentication(patrick())));

        assertThat(with).isEqualTo(without).doesNotContain("seenHere");
        assertThat(counts.violations("GraphController.graph.zoneReadable")).hasSize(1);
        assertThat(json(get("/graph").param("focus", SWALLOWTAIL).with(authentication(patrick()))))
                .isEqualTo(without);
        assertThat(counts.violations("GraphController.graph.zoneReadable")).hasSize(1);
    }

    /**
     * A viewer whose name breaks its rules is counted and answered the public graph, never an error. The principal
     * refuses such a name, so the scoping is asked directly with the request attribute the interceptor would write.
     */
    @Test
    void graph_viewerNameInvalid_ignored() {
        GraphView view = new GraphView(SWALLOWTAIL, List.of(), List.of(), null);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "Not A Name!");

        assertThat(zoneScoped.scoped(view, ZoneId.of(UUID.fromString(BACKYARD)), request)).isSameAs(view);
        assertThat(counts.violations("ZoneScopedGraphQuery.scoped.viewer"))
                .as("refused by the viewer check, before the journal is read").hasSize(1);
        assertThat(counts.violationsUnder("ZoneScopedGraphQuery.scoped.zoneSightingsLookup")).isEmpty();
    }

    @Test
    void graph_ownZone_countsOnFocusLinks_seenHereOnNodes() throws Exception {
        // the backyard: Patrick saw the swallowtail on the pipevine twice (eating, laying eggs), and nothing else there
        // touches the swallowtail
        mockMvc.perform(get("/graph").param("focus", SWALLOWTAIL).param("zone", BACKYARD)
                .with(authentication(patrick())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.zone.id").value(BACKYARD))
                .andExpect(jsonPath("$.zone.name").value("Backyard"))
                .andExpect(jsonPath("$.nodes[?(@.id == '" + SWALLOWTAIL + "')].seenHere").value(contains(2)))
                .andExpect(jsonPath("$.nodes[?(@.id == '" + PIPEVINE + "')].seenHere").value(contains(2)))
                .andExpect(jsonPath("$.nodes[?(@.id == 'plants/aesculus-californica')].seenHere")
                        .value(contains(0)))
                .andExpect(jsonPath("$.links[?(@.to == '" + PIPEVINE + "' && @.label == 'larva eats')].seen")
                        .value(contains(2)))
                .andExpect(jsonPath("$.links[?(@.to == 'plants/aesculus-californica')].seen")
                        .value(everyItem(org.hamcrest.Matchers.is(0))))
                .andExpect(jsonPath("$.links[?(@.label == 'seen here')]").isEmpty());
    }

    @Test
    void graph_seenPairNotInCatalogue_addedAsSeenHere() throws Exception {
        // Box 1: Patrick saw the honey bee on borage in two sightings; the catalogue links neither to the other.
        // Delia's own sighting there, in the same shared zone, never counts for Patrick.
        mockMvc.perform(get("/graph").param("focus", HONEY_BEE).param("zone", BOX_1)
                .with(authentication(patrick())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.zone.name").value("Box 1"))
                .andExpect(jsonPath("$.nodes[?(@.id == '" + BORAGE + "')].seenHere").value(contains(2)))
                .andExpect(jsonPath("$.nodes[?(@.id == '" + BORAGE + "')].kind").value(contains("plant")))
                .andExpect(jsonPath("$.links[?(@.label == 'seen here')].from").value(contains(HONEY_BEE)))
                .andExpect(jsonPath("$.links[?(@.label == 'seen here')].to").value(contains(BORAGE)))
                .andExpect(jsonPath("$.links[?(@.label == 'seen here')].seen").value(contains(2)))
                .andExpect(jsonPath("$.links[?(@.label == 'seen here')].why.elementary").value(contains(
                        "collecting nectar from ×1, collecting pollen from ×1, visiting ×1")));
        mockMvc.perform(get("/graph").param("focus", HONEY_BEE).param("zone", BOX_1)
                .with(authentication(delia())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.links[?(@.label == 'seen here')].seen").value(contains(1)))
                .andExpect(jsonPath("$.links[?(@.label == 'seen here')].why.elementary")
                        .value(contains("collecting nectar from ×1")));
    }

    private String json(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private static UsernamePasswordAuthenticationToken patrick() {
        return signedIn("patrick-way", "Patrick");
    }

    private static UsernamePasswordAuthenticationToken delia() {
        return signedIn("delia-durrell", "Delia");
    }

    private static UsernamePasswordAuthenticationToken signedIn(String name, String handle) {
        NaturalistPrincipal principal = new NaturalistPrincipal(NaturalistName.of(name), handle,
                name + "@naturalist.example", "{bcrypt}x", false, true, true);
        return new UsernamePasswordAuthenticationToken(principal, "n/a", principal.getAuthorities());
    }
}
