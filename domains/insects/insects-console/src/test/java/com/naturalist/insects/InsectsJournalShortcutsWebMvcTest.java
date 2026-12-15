package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.observation.test.ImageFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Observe and Add photo on a species page are journal shortcuts: each opens a new private sighting with the insect
 * filled in, and the photo goes on that form. The species page writes nothing itself, so its old observe and photo
 * posts are gone.
 */
@WebMvcTest
class InsectsJournalShortcutsWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";

    private static final String JOURNAL = "/journal/sightings/new?organism=insects%7CSPECIES%7Cbattus-philenor";

    @Autowired
    MockMvc mockMvc;

    @Test
    void speciesPage_observeLinksToJournal() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor").requestAttr(CURRENT_NATURALIST, "flora-mendez"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<a href=\"" + JOURNAL + "\">Observe</a>")));
    }

    @Test
    void speciesPage_addPhotoLinksToJournal() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<a href=\"" + JOURNAL + "\">Add photo</a>")))
                .andExpect(content().string(not(containsString("action=\"/insects/battus-philenor/images\""))))
                .andExpect(content().string(not(containsString("action=\"/insects/battus-philenor/observe\""))));
    }

    @Test
    void observePost_isGone() throws Exception {
        int status = mockMvc.perform(post("/insects/battus-philenor/observe").param("notes", "seen today")
                        .requestAttr(CURRENT_NATURALIST, "flora-mendez"))
                .andReturn().getResponse().getStatus();
        assertThat(status).isIn(404, 405);
    }

    @Test
    void addImagePost_isGone() throws Exception {
        MockMultipartFile image = new MockMultipartFile("image", "photo.jpg", "image/jpeg",
                ImageFixtures.decodableJpeg());
        int status = mockMvc.perform(multipart("/insects/battus-philenor/images").file(image)
                        .requestAttr(CURRENT_NATURALIST, "flora-mendez"))
                .andReturn().getResponse().getStatus();
        assertThat(status).isIn(404, 405);
    }
}
