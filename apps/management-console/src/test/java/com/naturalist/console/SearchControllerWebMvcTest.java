package com.naturalist.console;

import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end smoke test for the {@code /search} discovery surface
 * (M-Search-UI-B in {@code docs/plans/catalog-kernel-redirect.md}).
 */
@SpringBootTest
class SearchControllerWebMvcTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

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
    void search_withoutQuery_rendersFormWithoutHits() throws Exception {
        mockMvc.perform(get("/search").with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/html"))
                .andExpect(content().string(containsString("<form action=\"/search\"")))
                .andExpect(content().string(not(containsString("search-empty-state"))))
                .andExpect(content().string(not(containsString("search-domain-group"))));
    }

    @Test
    void search_forKnownGenus_returnsPlantHits() throws Exception {
        mockMvc.perform(get("/search").param("q", "aristolochia")
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Plants")))
                .andExpect(content().string(containsString("/plants/aristolochia-californica")));
    }

    @Test
    void search_forAmbiguousGenus_returnsBothTrifoliumSpecies() throws Exception {
        mockMvc.perform(get("/search").param("q", "trifolium")
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/plants/trifolium-incarnatum")))
                .andExpect(content().string(containsString("/plants/trifolium-repens")));
    }

    @Test
    void search_forCrab_groupsTheSpiderUnderArachnidsAndNotInsects() throws Exception {
        mockMvc.perform(get("/search").param("q", "crab")
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Arachnids")))
                .andExpect(content().string(containsString("/arachnids/misumessus-oblongus")))
                .andExpect(content().string(containsString("/arachnids/families/thomisidae")))
                .andExpect(content().string(not(containsString("/insects/misumessus-oblongus"))));
    }

    @Test
    void search_forRattlesnake_findsItUnderBirdsAndReptiles() throws Exception {
        mockMvc.perform(get("/search").param("q", "rattlesnake")
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Birds and reptiles")))
                .andExpect(content().string(containsString("/vertebrates/crotalus-oreganus")));
    }

    @Test
    void search_forAraneae_returnsNothingUnderInsects() throws Exception {
        mockMvc.perform(get("/search").param("q", "araneae")
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/arachnids/orders/araneae")))
                .andExpect(content().string(not(containsString("/insects/"))));
    }

    @Test
    void search_forUnknownTerm_rendersEmptyState() throws Exception {
        mockMvc.perform(get("/search").param("q", "qwzxv-unobtainium-flarble")
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("search-empty-state")))
                .andExpect(content().string(containsString("qwzxv-unobtainium-flarble")));
    }

    @Test
    void search_anonymous_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/search").param("q", "aristolochia"))
                .andExpect(status().is3xxRedirection())
                .andExpect(result ->
                        assertThat(result.getResponse().getRedirectedUrl()).contains("/login"));
    }

    @Test
    void search_forAnOverlongText_isCountedAndCut() throws Exception {
        mockMvc.perform(get("/search").param("q", "q".repeat(101))
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("q".repeat(100))))
                .andExpect(content().string(not(containsString("q".repeat(101)))));

        assertThat(counts.violations("SearchController.search.q")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }
}
