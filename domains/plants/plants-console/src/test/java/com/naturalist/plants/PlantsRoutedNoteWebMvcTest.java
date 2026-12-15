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
 * The identify page lands a naturalist on the identified rank's page with the model's routing note, and the mark that
 * EOL could not check the answer, as flash attributes; every plants rank page an identification can land on shows
 * them once, the note labelled as model-written and escaped. A {@code ?routed=} in a link is never shown.
 */
@WebMvcTest
class PlantsRoutedNoteWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = PlantsControllerTestConfig.DATABASE;

    private static final String NOTE = "Pipevines are plants, not fungi: green leaves <b>and</b> flowers.";

    private static final String ESCAPED = "Pipevines are plants, not fungi: green leaves &lt;b&gt;and&lt;/b&gt; flowers.";

    @Autowired
    MockMvc mockMvc;

    @Test
    void speciesPage_showsTheRoutedNote() throws Exception {
        assertShowsTheNote("/plants/aristolochia-californica");
    }

    @Test
    void genusPage_showsTheRoutedNote() throws Exception {
        assertShowsTheNote("/plants/genera/aristolochia");
    }

    @Test
    void familyPage_showsTheRoutedNote() throws Exception {
        assertShowsTheNote("/plants/families/aristolochiaceae");
    }

    @Test
    void orderPage_showsTheRoutedNote() throws Exception {
        assertShowsTheNote("/plants/orders/piperales");
    }

    private void assertShowsTheNote(String page) throws Exception {
        mockMvc.perform(get(page).flashAttr("routed", NOTE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("From the identifier (model-written):")))
                .andExpect(content().string(containsString(ESCAPED)));
    }

    @Test
    void rankPage_withoutRouted_showsNoNote() throws Exception {
        mockMvc.perform(get("/plants/families/aristolochiaceae"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("From the identifier"))))
                .andExpect(content().string(not(containsString("EOL could not check this answer"))));
    }

    @Test
    void rankPage_craftedRoutedLink_showsNothing() throws Exception {
        mockMvc.perform(get("/plants/families/aristolochiaceae").param("routed", NOTE))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("From the identifier"))))
                .andExpect(content().string(not(containsString(ESCAPED))));
    }

    @Test
    void rankPage_notCheckedAgainstEol_saysTheModelPlacedIt() throws Exception {
        mockMvc.perform(get("/plants/genera/aristolochia").flashAttr("routedNotCheckedAgainstEol", true))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "EOL could not check this answer, so it was placed by the model's own names.")));
    }
}
