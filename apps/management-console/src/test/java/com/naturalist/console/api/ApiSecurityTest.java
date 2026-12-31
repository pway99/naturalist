package com.naturalist.console.api;

import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.hamcrest.Matchers;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The naturalist app's API behind the app's real security chain (ADR-030 D8): the public graph is open to anyone,
 * and a refusal under {@code /api/} is a problem, never a redirect to the login page or an HTML error page.
 */
@SpringBootTest
class ApiSecurityTest {

    @Autowired
    WebApplicationContext context;

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void graph_anonymous_isServed() throws Exception {
        mockMvc.perform(get("/api/v1/graph").param("focus", "insects/battus-philenor"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.focus").value("insects/battus-philenor"))
                .andExpect(jsonPath("$.nodes[0].kindLabel").value("Insect"));
    }

    @Test
    void insectSpecies_anonymous_isServedUncached() throws Exception {
        mockMvc.perform(get("/api/v1/insects/species/battus-philenor"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")))
                .andExpect(jsonPath("$.id").value("insects/battus-philenor"))
                .andExpect(jsonPath("$.viewer.signedIn").value(false));
    }

    @Test
    void insectOrders_anonymous_isServed() throws Exception {
        mockMvc.perform(get("/api/v1/insects/orders"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Cache-Control", "no-cache"))
                .andExpect(jsonPath("$.orders").isNotEmpty())
                .andExpect(jsonPath("$.trees.ranks").isNotEmpty());
    }

    @Test
    void insectSpecies_unknown_isAProblem404() throws Exception {
        mockMvc.perform(get("/api/v1/insects/species/unobtainium-moth"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void graph_noFocus_answersTheFeaturedEntry() throws Exception {
        mockMvc.perform(get("/api/v1/graph"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.focus").value("insects/battus-philenor"));
    }

    @Test
    void graph_unknownFocus_isAProblem404() throws Exception {
        mockMvc.perform(get("/api/v1/graph").param("focus", "insects/unobtainium"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    /** Only the caching is settled here: the clues themselves have a second, and {@code CluesWiringTest} reads them. */
    @Test
    void clues_anonymous_areServed_andCheckedAgainOnEveryVisit() throws Exception {
        mockMvc.perform(get("/api/v1/clues").param("focus", "insects/battus-philenor"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().stringValues("Cache-Control", "no-cache"))
                .andExpect(header().doesNotExist("Pragma"))
                .andExpect(header().doesNotExist("Expires"))
                .andExpect(jsonPath("$.focus").value("insects/battus-philenor"));
    }

    @Test
    void clues_withoutAFocus_isAProblem404() throws Exception {
        mockMvc.perform(get("/api/v1/clues"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("No entry with clues has that name."));
    }

    /** Only reading is public: the same path by any other method needs a sign-in. */
    @Test
    void clues_postAnonymous_isAProblem401() throws Exception {
        mockMvc.perform(post("/api/v1/clues").param("focus", "insects/battus-philenor").with(csrf()))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void unpermittedApiPath_anonymous_isAProblem401NotARedirect() throws Exception {
        mockMvc.perform(get("/api/v1/journal"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void unpermittedApiPath_anonymousBrowser_isStillAProblem401() throws Exception {
        mockMvc.perform(get("/api/v1/journal").accept(MediaType.TEXT_HTML))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void apiWrite_withoutCsrf_isAProblem403_countedUnderItsRule() throws Exception {
        mockMvc.perform(post("/api/v1/graph").with(user("pat")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));

        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.csrfTokenValid")).hasSize(1);
    }

    @Test
    void consoleRefusal_isStillTheConsoles403() throws Exception {
        mockMvc.perform(get("/admin/catalog").with(user("pat")).accept(MediaType.TEXT_HTML))
                .andExpect(status().isForbidden())
                .andExpect(result -> assertThat(String.valueOf(result.getResponse().getContentType()))
                        .doesNotContain(MediaType.APPLICATION_PROBLEM_JSON_VALUE));
    }

    @Test
    void unknownApiPath_signedIn_isAProblem404() throws Exception {
        mockMvc.perform(get("/api/v1/nothing-here").with(user("pat")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void consoleRoute_anonymous_stillRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/journal"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void apiWrite_signedInWithCsrf_isAnsweredByTheApi() throws Exception {
        mockMvc.perform(post("/api/v1/graph").with(user("pat")).with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }
}
