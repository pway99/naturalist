package com.naturalist.arachnids;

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
 * EOL could not check the answer, as flash attributes; every arachnids rank page an identification can land on shows
 * them once, the note labelled as model-written and escaped. A {@code ?routed=} in a link is never shown.
 */
@WebMvcTest
class ArachnidsRoutedNoteWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    private static final String NOTE = "Spiders are arachnids, not insects: eight legs <b>and</b> two body parts.";

    private static final String ESCAPED = "Spiders are arachnids, not insects: eight legs &lt;b&gt;and&lt;/b&gt; two body parts.";

    @Autowired
    MockMvc mockMvc;

    @Test
    void speciesPage_showsTheRoutedNote() throws Exception {
        assertShowsTheNote("/arachnids/argiope-aurantia");
    }

    @Test
    void genusPage_showsTheRoutedNote() throws Exception {
        assertShowsTheNote("/arachnids/genera/argiope");
    }

    @Test
    void familyPage_showsTheRoutedNote() throws Exception {
        assertShowsTheNote("/arachnids/families/araneidae");
    }

    @Test
    void orderPage_showsTheRoutedNote() throws Exception {
        assertShowsTheNote("/arachnids/orders/araneae");
    }

    private void assertShowsTheNote(String page) throws Exception {
        mockMvc.perform(get(page).flashAttr("routed", NOTE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("From the identifier (model-written):")))
                .andExpect(content().string(containsString(ESCAPED)));
    }

    @Test
    void rankPage_withoutRouted_showsNoNote() throws Exception {
        mockMvc.perform(get("/arachnids/families/araneidae"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("From the identifier"))))
                .andExpect(content().string(not(containsString("EOL could not check this answer"))));
    }

    @Test
    void rankPage_craftedRoutedLink_showsNothing() throws Exception {
        mockMvc.perform(get("/arachnids/families/araneidae").param("routed", NOTE))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("From the identifier"))))
                .andExpect(content().string(not(containsString(ESCAPED))));
    }

    @Test
    void rankPage_notCheckedAgainstEol_saysTheModelPlacedIt() throws Exception {
        mockMvc.perform(get("/arachnids/genera/argiope").flashAttr("routedNotCheckedAgainstEol", true))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "EOL could not check this answer, so it was placed by the model's own names.")));
    }
}
