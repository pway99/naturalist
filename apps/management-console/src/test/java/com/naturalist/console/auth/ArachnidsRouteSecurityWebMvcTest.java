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
 * The arachnids pages are public catalog, browsed anonymously like the insects and plants pages, and the
 * primary navigation carries an Arachnids entry of its own beside Insects. App-level (real security chain).
 */
@SpringBootTest
class ArachnidsRouteSecurityWebMvcTest {

    @Autowired
    WebApplicationContext context;
    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void speciesPage_anonymous_isPermittedAndNavLinksArachnids() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/misumessus-oblongus"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("<a href=\"/arachnids\">Arachnids</a>")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Green Crab Spider")));
    }

    @Test
    void orderList_anonymous_isPermitted() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/orders"))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }
}
