package com.naturalist.clues;

import com.naturalist.catalog.GraphFocus;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** {@code GET /api/v1/clues}: an entry's clues with their links and sources, and what it answers when there are none. */
@SpringBootTest(classes = CluesRestApiTestApplication.class)
class CluesRestControllerTest {

    @RegisterExtension
    static NaturalistTestExtension nte = CluesRestApiTestApplication.DATABASE;

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void anonymous_isAnswered() throws Exception {
        clues("insects/battus-philenor")
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().stringValues("Cache-Control", "no-cache"))
                .andExpect(jsonPath("$.focus").value("insects/battus-philenor"))
                .andExpect(jsonPath("$.complete").value(true));
    }

    @Test
    void swallowtail_threeCluesWithSources() throws Exception {
        clues("insects/battus-philenor")
                .andExpect(jsonPath("$.clues", hasSize(3)))
                .andExpect(jsonPath("$.clues[*].kind", contains("eaten-by", "flowers", "young-on")))
                .andExpect(jsonPath("$.clues[0].prompt.preschool").value("Something with eight legs was found eating one. What was it?"))
                .andExpect(jsonPath("$.clues[0].answer.id").value("arachnids/argiope-aurantia"))
                .andExpect(jsonPath("$.clues[0].answer.scientificName").value("Argiope aurantia"))
                .andExpect(jsonPath("$.clues[0].answer.says.preschool").value("It was found eating one."))
                .andExpect(jsonPath("$.clues[0].answer.records").value(1))
                .andExpect(jsonPath("$.clues[0].answer.credit.original").value(startsWith("iNaturalist observation ")))
                .andExpect(jsonPath("$.clues[0].answer.credit.originalLink").value(startsWith("https://www.inaturalist.org/")))
                .andExpect(jsonPath("$.clues[*].answer.credit.collector",
                        everyItem(is("Global Biotic Interactions (Poelen et al., 2014)"))))
                .andExpect(jsonPath("$.clues[*].answer.credit.collectorLink",
                        everyItem(is("https://doi.org/10.1016/j.ecoinf.2014.08.005"))))
                .andExpect(jsonPath("$.clues[*].answer.credit.record", everyItem(startsWith("https://eol.org/"))));
    }

    /** What the catalogue lacks is an invitation: a name, and no entry to follow. */
    @Test
    void anUncataloguedAnswer_hasAnInvitationAndNoLink() throws Exception {
        clues("insects/battus-philenor")
                .andExpect(jsonPath("$.clues[1].answer.id").value(nullValue()))
                .andExpect(jsonPath("$.clues[1].answer.url").value(nullValue()))
                .andExpect(jsonPath("$.clues[1].answer.focusable").value(false))
                .andExpect(jsonPath("$.clues[1].answer.invitation.elementary")
                        .value("Not catalogued yet. Does it live near you?"));
    }

    @Test
    void honeyBee_spiderLinksToItsConsolePage() throws Exception {
        clues("insects/apis-mellifera")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clues[2].answer.id").value("arachnids/phidippus-audax"))
                .andExpect(jsonPath("$.clues[2].answer.url").value("/arachnids/phidippus-audax"))
                .andExpect(jsonPath("$.clues[2].answer.focusable").value(false))
                .andExpect(jsonPath("$.clues[2].answer.invitation").value(nullValue()))
                .andExpect(jsonPath("$.clues[1].answer.id").value("plants/trifolium-repens"))
                .andExpect(jsonPath("$.clues[1].answer.focusable").value(true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Not A Focus", "insects", "insects/", "/battus-philenor", "insects/battus-philenor/x",
            "insects/<script>", "chemistry/Aristolochic"})
    void malformedFocus_is404(String focus) throws Exception {
        refused(clues(focus));

        assertThat(counts.violations("CluesRestController.clues.focusShape")).hasSize(1);
    }

    @Test
    void overlongFocus_is404() throws Exception {
        refused(clues("insects/" + "a".repeat(GraphFocus.MAX_LENGTH)));

        assertThat(counts.violations("CluesRestController.clues.focus")).hasSize(1);
    }

    @Test
    void noFocus_is404() throws Exception {
        refused(mockMvc.perform(get("/api/v1/clues")));
    }

    @Test
    void aFocusThatNamesNothing_hasNoClues_andIsComplete() throws Exception {
        clues("insects/unobtainium")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clues", empty()))
                .andExpect(jsonPath("$.complete").value(true));
    }

    /** {@link ClueQuery} answers a failed lookup, and never throws for it; the route hands that on as an answer. */
    @Test
    void lookupFails_is200AndNotComplete() throws Exception {
        ClueQuery down = focus -> new Clues(focus, List.of(), false);
        MockMvc overADownDatabase = MockMvcBuilders.standaloneSetup(
                new CluesRestController(down, ref -> null, List.of())).build();

        overADownDatabase.perform(get("/api/v1/clues").param("focus", "insects/battus-philenor"))
                .andExpect(status().isOk())
                .andExpect(header().stringValues("Cache-Control", "no-cache"))
                .andExpect(jsonPath("$.focus").value("insects/battus-philenor"))
                .andExpect(jsonPath("$.clues", empty()))
                .andExpect(jsonPath("$.complete").value(false));
    }

    @Test
    void post_isNotAnswered() throws Exception {
        mockMvc.perform(post("/api/v1/clues").param("focus", "insects/battus-philenor"))
                .andExpect(status().isMethodNotAllowed());
    }

    private ResultActions clues(String focus) throws Exception {
        return mockMvc.perform(get("/api/v1/clues").param("focus", focus));
    }

    private static void refused(ResultActions answer) throws Exception {
        answer.andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("No entry with clues has that name."));
    }
}
