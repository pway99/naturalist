package com.naturalist.console;

import com.naturalist.console.auth.NaturalistPrincipal;
import com.naturalist.catalog.GraphFocus;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The home page: the opening copy, the embedded relationship graph and its server-rendered link list. */
@SpringBootTest
class HomeGraphWebMvcTest {

    private static final String FALLBACK_NOTE = "That link names nothing the graph can start from";

    private static final String DATA_OPEN = "<script type=\"application/json\" id=\"graph-data\">";

    @Autowired
    WebApplicationContext context;

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void home_showsNewCopy() throws Exception {
        String page = home("/");
        assertThat(page)
                .contains("<em>A virtual lab for naturalists of every age.</em>")
                .contains("each keep growing")
                .doesNotContain("iNaturalist")
                .doesNotContain("The engineering is the point");
    }

    @Test
    void home_defaultFocus_embedsSwallowtailGraph() throws Exception {
        String data = dataBlock(home("/"));
        assertThat(data)
                .contains("\"focus\":\"insects/battus-philenor\"")
                .contains("\"id\":\"plants/aristolochia-californica\"")
                .contains("\"label\":\"larva eats\"");
    }

    @Test
    void home_rendersLinkListWithoutJs() throws Exception {
        String page = home("/");
        // the link list is outside the data block, so it reads with no script at all
        String outsideData = page.replace(dataBlock(page), "");
        assertThat(outsideData)
                .contains("href=\"/?focus=plants/aristolochia-californica\"")
                .contains("larva eats");
    }

    @Test
    void home_focusOnAPlant_centresThePlant() throws Exception {
        String data = dataBlock(home("/?focus=plants/aristolochia-californica"));
        assertThat(data).contains("\"focus\":\"plants/aristolochia-californica\"");
    }

    @Test
    void home_panelShowsThePhotoOfTheFocus_andNoneWhenItHasNone() throws Exception {
        String page = home("/?focus=plants/aristolochia-californica");
        assertThat(page.replace(dataBlock(page), ""))
                .contains("src=\"/photos/019b2a00-2002-7000-8000-000000002002/tile\"");
        assertThat(dataBlock(page)).contains("\"photo\":\"019b2a00-2002-7000-8000-000000002002\"");

        assertThat(home("/?focus=chemistry/aristolochic-acid-i")).doesNotContain("class=\"graph-photo\"");
    }

    @Test
    void home_focusOnAnUncataloguedPlant_invitesASighting() throws Exception {
        String page = home("/?focus=plants/aesculus-californica");
        assertThat(dataBlock(page)).contains("\"focus\":\"plants/aesculus-californica\"");
        String panel = page.replace(dataBlock(page), "");
        assertThat(panel)
                .contains("Not catalogued yet. Can you find it?")
                .contains("href=\"/journal/sightings/new?lookingFor=Aesculus+californica\"")
                .doesNotContain(FALLBACK_NOTE);
    }

    @Test
    void home_badFocus_fallsBackTo200() throws Exception {
        for (String bad : new String[]{"nope", "plants/", "/x", "fungi/amanita", "insects/not-a-real-insect", "plants/no-such-plant",
                "insects/syrphidae", ""}) {
            String data = dataBlock(home("/?focus=" + bad));
            assertThat(data).as(bad).contains("\"focus\":\"insects/battus-philenor\"");
        }
        assertThat(home("/?focus=nope")).contains(FALLBACK_NOTE);
        assertThat(home("/")).doesNotContain(FALLBACK_NOTE);
    }

    @Test
    void home_overlongFocus_fallsBackWithTheNote() throws Exception {
        String page = home("/?focus=insects/" + "a".repeat(GraphFocus.MAX_LENGTH));
        assertThat(dataBlock(page)).contains("\"focus\":\"insects/battus-philenor\"");
        assertThat(page).contains(FALLBACK_NOTE);
    }

    @Test
    void home_graphJson_escapesAngleBrackets() throws Exception {
        String data = dataBlock(home("/"));
        assertThat(data).doesNotContain("<").doesNotContain(">");
        assertThat(HomeController.scriptSafe("{\"d\":\"</script><b>&\"}"))
                .isEqualTo("{\"d\":\"\\u003c/script\\u003e\\u003cb\\u003e\\u0026\"}")
                .doesNotContain("</script>");
    }

    @Test
    void home_validZone_passesZoneToScript() throws Exception {
        String backyard = "019b1beb-d900-7886-8348-4914a9e51501";
        String uri = "/?focus=insects/battus-philenor&zone=" + backyard;
        NaturalistPrincipal principal = new NaturalistPrincipal(NaturalistName.of("patrick-way"), "Patrick",
                "patrick-way@naturalist.example", "{bcrypt}x", false, true, true);
        String page = mockMvc.perform(get(uri).with(authentication(
                new UsernamePasswordAuthenticationToken(principal, "n/a", principal.getAuthorities()))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(page).contains("data-zone=\"" + backyard + "\"").contains("class=\"graph-zone\"")
                .contains("Backyard");
        assertThat(dataBlock(page)).contains("\"seenHere\":2").contains("\"zone\":{\"id\":\"" + backyard);

        // a visitor's page is today's: no zone handed to the script, no chip, no counts
        String visitor = home(uri);
        assertThat(visitor).doesNotContain("data-zone").doesNotContain("class=\"graph-zone\"");
        assertThat(dataBlock(visitor)).doesNotContain("seenHere");
        assertThat(dataBlock(visitor)).isEqualTo(dataBlock(home("/?focus=insects/battus-philenor")));
    }

    @Test
    void home_zoneGarbage_countedWhereItArrives_answersThePublicPage() throws Exception {
        NaturalistPrincipal principal = new NaturalistPrincipal(NaturalistName.of("patrick-way"), "Patrick",
                "patrick-way@naturalist.example", "{bcrypt}x", false, true, true);
        String plain = mockMvc.perform(get("/?focus=insects/battus-philenor").with(authentication(
                new UsernamePasswordAuthenticationToken(principal, "n/a", principal.getAuthorities()))))
                .andReturn().getResponse().getContentAsString();
        String garbage = mockMvc.perform(get("/?focus=insects/battus-philenor&zone=garbage").with(authentication(
                new UsernamePasswordAuthenticationToken(principal, "n/a", principal.getAuthorities()))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(dataBlock(garbage)).isEqualTo(dataBlock(plain)).doesNotContain("seenHere");
        assertThat(garbage).doesNotContain("data-zone=\"0");
        assertThat(counts.violations("HomeController.home.zoneReadable")).hasSize(1);
    }

    private String home(String uri) throws Exception {
        return mockMvc.perform(get(uri))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** The text between the graph data block's tags. */
    private static String dataBlock(String page) {
        int open = page.indexOf(DATA_OPEN);
        assertThat(open).as("graph data block").isNotNegative();
        int start = open + DATA_OPEN.length();
        int end = page.indexOf("</script>", start);
        return page.substring(start, end);
    }
}
