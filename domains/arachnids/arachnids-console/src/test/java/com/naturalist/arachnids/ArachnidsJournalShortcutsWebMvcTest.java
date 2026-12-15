package com.naturalist.arachnids;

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

/**
 * Observe and Add photo on a species page are journal shortcuts: each opens a new private sighting with the species
 * filled in, and the photo goes on that form. Signed out, the journal sends the visitor to log in.
 */
@WebMvcTest
class ArachnidsJournalShortcutsWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    private static final String JOURNAL = "/journal/sightings/new?organism=arachnids%7CSPECIES%7Cargiope-aurantia";

    @Autowired
    MockMvc mockMvc;

    @Test
    void speciesPage_observeLinksToJournal() throws Exception {
        mockMvc.perform(get("/arachnids/argiope-aurantia"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<a href=\"" + JOURNAL + "\">Observe</a>")));
    }

    @Test
    void speciesPage_addPhotoLinksToJournal() throws Exception {
        mockMvc.perform(get("/arachnids/argiope-aurantia"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<a href=\"" + JOURNAL + "\">Add photo</a>")));
    }
}
