package com.naturalist.console.auth;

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
 * The tree of life is public, browsed anonymously like the clade pages of the organism domains it links to. App-level
 * (real security chain).
 */
@SpringBootTest
class CladesRouteSecurityWebMvcTest {

    @Autowired
    WebApplicationContext context;
    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void index_anonymous_isPermitted() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/clades"))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    void cladePage_anonymous_isPermitted() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/clades/holometabola"))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }
}
