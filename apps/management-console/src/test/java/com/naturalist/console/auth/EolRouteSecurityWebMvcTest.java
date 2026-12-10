package com.naturalist.console.auth;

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
 * The EOL browser is public, browsed anonymously like the catalogue, and the navigation's Tree of Life group carries
 * an Encyclopedia of Life entry. Under the mock-data doubles the pages read the EOL seed slice. App-level (real
 * security chain).
 */
@SpringBootTest
class EolRouteSecurityWebMvcTest {

    @Autowired
    WebApplicationContext context;
    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void taxonPage_anonymous_isPermittedWithAttributedFacts_andNavLinksEol() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/eol/pages/1045608"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("<a href=\"/eol\">Encyclopedia of Life</a>")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Apis mellifera")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("https://eol.org/records/")));
    }

    @Test
    void index_anonymous_isPermitted() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/eol"))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }
}
