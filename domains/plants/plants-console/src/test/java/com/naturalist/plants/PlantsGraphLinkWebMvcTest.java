package com.naturalist.plants;

import com.naturalist.data.NaturalistTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A plant species page links to the home page's relationship graph centred on that plant. A genus page does not:
 * the graph draws a genus as a rectangle it cannot centre on.
 */
@WebMvcTest
class PlantsGraphLinkWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = PlantsControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    @Test
    void speciesPage_linksToTheGraphCentredOnThePlant() throws Exception {
        mockMvc.perform(get("/plants/anethum-graveolens"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<a href=\"/?focus=plants/anethum-graveolens\">See how it connects")));
    }

    @Test
    void genusPage_hasNoGraphLink() throws Exception {
        mockMvc.perform(get("/plants/genera/anethum"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/?focus="))));
    }
}
