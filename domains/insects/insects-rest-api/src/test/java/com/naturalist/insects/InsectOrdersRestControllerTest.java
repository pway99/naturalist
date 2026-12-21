package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** {@code GET /api/v1/insects/orders}: the tree rows and a page of orders, the same for every visitor. */
@SpringBootTest(classes = InsectsRestApiTestApplication.class)
class InsectOrdersRestControllerTest {

    @RegisterExtension
    static NaturalistTestExtension nte = InsectsRestApiTestApplication.DATABASE;

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void orders_answersTheTreesAndTheFirstPage() throws Exception {
        mockMvc.perform(get("/api/v1/insects/orders"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Cache-Control", "no-cache"))
                .andExpect(jsonPath("$.pageNumber").value(0))
                .andExpect(jsonPath("$.hasMore").value(false))
                .andExpect(jsonPath("$.orders[*].slug", hasItem("lepidoptera")))
                .andExpect(jsonPath("$.orders[?(@.slug == 'lepidoptera')].growth.kind").value(hasItem("complete")))
                .andExpect(jsonPath("$.trees.lineage[0].label").value("Eukaryota"))
                .andExpect(jsonPath("$.trees.clades[-1:].clade").value(hasItem("insecta")))
                .andExpect(jsonPath("$.trees.ranks[-1:].label").value(hasItem("Insecta")));
    }

    @Test
    void orders_aPageBelowTheFirst_isTheFirst() throws Exception {
        mockMvc.perform(get("/api/v1/insects/orders").param("page", "-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pageNumber").value(0));
    }

    @Test
    void orders_aPagePastTheLast_isEmpty() throws Exception {
        mockMvc.perform(get("/api/v1/insects/orders").param("page", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orders").isEmpty())
                .andExpect(jsonPath("$.hasMore").value(false))
                .andExpect(jsonPath("$.trees.ranks").isNotEmpty());
    }
}
