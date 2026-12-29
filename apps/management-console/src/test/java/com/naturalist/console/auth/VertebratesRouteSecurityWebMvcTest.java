package com.naturalist.console.auth;

import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * The birds and reptiles pages are public catalog, browsed anonymously like the insects and plants pages, and the
 * primary navigation carries an entry for each group. App-level (real security chain).
 */
@SpringBootTest
class VertebratesRouteSecurityWebMvcTest {

    @Autowired
    WebApplicationContext context;
    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void everyPage_anonymous_isPermittedAndNavLinksBothGroups() throws Exception {
        for (String path : List.of("/birds", "/reptiles", "/vertebrates", "/vertebrates/orders",
                "/vertebrates/calypte-anna", "/vertebrates/clades/aves")) {
            mockMvc.perform(MockMvcRequestBuilders.get(path))
                    .andExpect(MockMvcResultMatchers.status().isOk())
                    .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("<a href=\"/birds\">Birds</a>")))
                    .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("<a href=\"/reptiles\">Reptiles</a>")));
        }
    }

    @Test
    void aSpeciesPage_showsItsSources() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/vertebrates/crotalus-oreganus"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("naturalist-citation")));
    }
}
