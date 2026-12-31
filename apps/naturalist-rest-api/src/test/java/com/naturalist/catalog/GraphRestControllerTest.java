package com.naturalist.catalog;

import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.restapi.ApiTestApplication;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** {@code GET /api/v1/graph}, and the problem shape of what the API refuses. */
@SpringBootTest(classes = ApiTestApplication.class)
class GraphRestControllerTest {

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
    void graph_namedFocus_answersTheViewAroundIt() throws Exception {
        mockMvc.perform(get("/api/v1/graph").param("focus", "insects/battus-philenor"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.focus").value("insects/battus-philenor"))
                .andExpect(jsonPath("$.complete").value(true))
                .andExpect(jsonPath("$.nodes[0].id").value("insects/battus-philenor"))
                .andExpect(jsonPath("$.nodes[0].kindLabel").value("Insect"))
                .andExpect(jsonPath("$.nodes[0].photo").value("019b2a00-1002-7000-8000-000000001002"))
                .andExpect(jsonPath("$.nodes[0].url").value("/app/insects/battus-philenor"))
                .andExpect(jsonPath("$.nodes[?(@.id == 'plants/aristolochia-californica')].url")
                        .value("/plants/aristolochia-californica"))
                .andExpect(jsonPath("$.nodes[0].description.preschool").value("It munches the vine."))
                .andExpect(jsonPath("$.nodes[?(@.id == 'plants/aesculus-californica')].label")
                        .value("Aesculus californica"))
                .andExpect(jsonPath("$.nodes[?(@.id == 'plants/aesculus-californica')].known").value(false))
                .andExpect(jsonPath("$.nodes[?(@.id == 'plants/aesculus-californica')].focusable").value(true))
                .andExpect(jsonPath("$.links[?(@.to == 'plants/centaurea-solstitialis')].inherited")
                        .value("Papilionidae"));
    }

    @Test
    void graph_asksItsQuestionsInOrder_andSaysWhereASightingIsRecorded() throws Exception {
        mockMvc.perform(get("/api/v1/graph").param("focus", "insects/battus-philenor"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[*].key", contains("larva-eats-from", "drinks-nectar-from")))
                .andExpect(jsonPath("$.questions[0].words.preschool").value("What do its babies eat?"))
                .andExpect(jsonPath("$.questions[0].why.preschool").value("It munches the vine."))
                .andExpect(jsonPath("$.questions[0].answers[0].id").value("plants/aristolochia-californica"))
                .andExpect(jsonPath("$.questions[1].answers[*].id",
                        contains("plants/aesculus-californica", "plants/centaurea-solstitialis")))
                .andExpect(jsonPath("$.questions[1].answers[1].inherited").value("Papilionidae"))
                .andExpect(jsonPath("$.nodes[0].sightingUrl")
                        .value("/journal/sightings/new?organism=battus-philenor"))
                .andExpect(jsonPath("$.nodes[?(@.id == 'plants/aesculus-californica')].sightingUrl")
                        .value("/journal/sightings/new?lookingFor=aesculus-californica"));
    }

    @Test
    void graph_noFocus_answersTheFeaturedEntry() throws Exception {
        mockMvc.perform(get("/api/v1/graph"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.focus").value(NamedValues.value(GraphFocus.DEFAULT)));

        assertThat(counts.violationsUnder("GraphRestController.graph")).as("no focus is no bad link").isEmpty();
    }

    @Test
    void graph_uncataloguedFocusALinkTouches_centresOnIt() throws Exception {
        mockMvc.perform(get("/api/v1/graph").param("focus", "plants/aesculus-californica"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].known").value(false));
    }

    @Test
    void graph_unknownFocus_isAProblem404() throws Exception {
        mockMvc.perform(get("/api/v1/graph").param("focus", "insects/unobtainium"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"));
    }

    @Test
    void graph_malformedFocus_isAProblem404() throws Exception {
        mockMvc.perform(get("/api/v1/graph").param("focus", "Not A Focus"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        assertThat(counts.violations("GraphRestController.graph.focus")).hasSize(1);
    }

    @Test
    void unknownApiPath_isAProblem404() throws Exception {
        mockMvc.perform(get("/api/v1/nothing-here"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("No API route answers this path."));
    }

    @Test
    void graph_post_isNotAnsweredWithTheGraph() throws Exception {
        mockMvc.perform(post("/api/v1/graph"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void around_aFocusNoCallerChecked_isRefused() {
        AppGraphQuery query = context.getBean(AppGraphQuery.class);

        assertThatThrownBy(() -> query.around(GraphFocus.of("Not A Focus"))).isInstanceOf(InvariantViolationException.class);

        assertThat(counts.violations("AppGraphQuery.around.focus")).hasSize(1);
    }
}
