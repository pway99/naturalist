package com.naturalist.ecology.console;

import com.naturalist.data.NaturalistTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A new sighting names what the naturalist set out to find when the relationship graph sent them from an organism
 * not catalogued yet ({@code ?lookingFor=}). The hint is outside input: shown escaped, dropped when blank or
 * overlong, and never a participant.
 */
@WebMvcTest
class JournalControllerLookingForTest {

    @RegisterExtension
    static final NaturalistTestExtension database = JournalControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";
    private static final String PATRICK = "patrick-way";
    private static final String HINT = "You set out to find";

    @Autowired
    MockMvc mockMvc;

    private String form(String lookingFor) throws Exception {
        return mockMvc.perform(get("/journal/sightings/new").param("lookingFor", lookingFor)
                .requestAttr(CURRENT_NATURALIST, PATRICK))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void newSighting_lookingFor_namesItAndLeavesTheParticipantsEmpty() throws Exception {
        String html = form("Ochlodes sylvanoides");

        assertThat(html).contains(HINT).contains("<em>Ochlodes sylvanoides</em>");
        assertThat(html).doesNotContain("value=\"Ochlodes sylvanoides\"");
    }

    @Test
    void newSighting_lookingFor_isEscaped() throws Exception {
        assertThat(form("<b>Aesculus</b>")).contains("&lt;b&gt;Aesculus&lt;/b&gt;").doesNotContain("<b>Aesculus</b>");
    }

    @Test
    void newSighting_lookingForBlankOrOverlong_isDropped() throws Exception {
        assertThat(form("  ")).doesNotContain(HINT);
        assertThat(form("a".repeat(121))).doesNotContain(HINT);
        assertThat(form("a".repeat(120))).contains(HINT);
    }
}
