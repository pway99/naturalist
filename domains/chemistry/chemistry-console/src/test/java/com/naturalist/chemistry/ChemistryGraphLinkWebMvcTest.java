package com.naturalist.chemistry;

import com.naturalist.data.NaturalistTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A compound's page links to the home page's relationship graph centred on that compound. */
@WebMvcTest
class ChemistryGraphLinkWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ChemistryControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    @Test
    void compoundPage_linksToTheGraphCentredOnTheCompound() throws Exception {
        mockMvc.perform(get("/chemistry/aristolochic-acid-i"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<a href=\"/?focus=chemistry/aristolochic-acid-i\">See how it connects")));
    }
}
