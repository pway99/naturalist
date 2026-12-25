package com.naturalist.console.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/**
 * The public relationship graph draws a compound's 3D model, so the model alone is public; the rest of chemistry
 * needs a signed-in naturalist. App-level (real security chain).
 */
@SpringBootTest
class ChemistryRouteSecurityWebMvcTest {

    @Autowired
    WebApplicationContext context;
    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void structure_anonymous_isPermitted() throws Exception {
        mockMvc.perform(get("/chemistry/aristolochic-acid-ii/structure.sdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("chemical/x-mdl-sdfile"))
                .andExpect(content().string(containsString("M  END")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/chemistry", "/chemistry/aristolochic-acid-ii",
            "/chemistry/aristolochic-acid-ii/depiction.svg", "/chemistry/elements"})
    void restOfChemistry_anonymous_isSentToSignIn(String path) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void structure_anonymousPost_isNotOpened() throws Exception {
        mockMvc.perform(post("/chemistry/aristolochic-acid-ii/structure.sdf").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }
}
