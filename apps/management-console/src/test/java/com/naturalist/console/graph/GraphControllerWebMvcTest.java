package com.naturalist.console.graph;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The public {@code /graph} endpoint: the one-hop neighbourhood of an insect, plant or compound as JSON. */
@SpringBootTest
class GraphControllerWebMvcTest {

    @Autowired
    WebApplicationContext context;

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
}
