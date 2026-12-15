package com.naturalist.insects;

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
 * The identify page lands a naturalist on the identified rank's page with the model's routing note as
 * {@code ?routed=}; every insects rank page shows it once, labelled as model-written and escaped.
 */
@WebMvcTest
class InsectsRoutedNoteWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    private static final String NOTE = "EOL places this in Insecta: six legs <b>and</b> three body parts.";

    private static final String ESCAPED = "EOL places this in Insecta: six legs &lt;b&gt;and&lt;/b&gt; three body parts.";

    @Autowired
    MockMvc mockMvc;

    @Test
    void speciesPage_showsTheRoutedNote() throws Exception {
        assertShowsTheNote("/insects/battus-philenor");
    }

    @Test
    void genusPage_showsTheRoutedNote() throws Exception {
        assertShowsTheNote("/insects/genera/battus");
    }

    @Test
    void familyPage_showsTheRoutedNote() throws Exception {
        assertShowsTheNote("/insects/families/papilionidae");
    }

    @Test
    void orderPage_showsTheRoutedNote() throws Exception {
        assertShowsTheNote("/insects/orders/lepidoptera");
    }

    private void assertShowsTheNote(String page) throws Exception {
        mockMvc.perform(get(page).param("routed", NOTE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("From the identifier (model-written):")))
                .andExpect(content().string(containsString(ESCAPED)));
    }

    @Test
    void rankPage_withoutRouted_showsNoNote() throws Exception {
        mockMvc.perform(get("/insects/families/papilionidae"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("From the identifier"))));
    }

    @Test
    void rankPage_cutsAnOverLongNote() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor").param("routed", "x".repeat(600)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("x".repeat(501)))));
    }
}
