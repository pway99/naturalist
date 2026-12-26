package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismObservation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The notes limit belongs to {@link OrganismObservation}. The notes edit stops an over-long note itself: it counts
 * the refusal under its own name and answers {@code ?error=notes} without calling the command, so the command's own
 * notes check never counts it and nothing is written.
 */
@WebMvcTest
class ObservationNotesWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";

    private static final NaturalistName ME = NaturalistName.of("pat-way");

    private static final InsectSpeciesName SPECIES = InsectSpeciesName.of("battus-philenor");

    private static final String TOO_LONG = "a".repeat(OrganismObservation.MAX_NOTES_LENGTH + 1);

    @Autowired
    MockMvc mockMvc;

    @Test
    void detail_rendersNotesError() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor?error=notes").requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Notes can be at most 2000 characters; nothing was saved.")));
    }

    @Test
    void updateNotes_notesOverMaxLength_redirectsWithNotesError_andLeavesNotesUnchanged() throws Exception {
        InsectObservationId id = InsectsControllerTestConfig.observed(SPECIES, ME, "old");

        mockMvc.perform(post("/insects/battus-philenor/notes")
                .param("observationId", NamedValues.value(id).toString())
                .param("notes", TOO_LONG)
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/battus-philenor?error=notes"));

        assertThat(database.counts().violations("InsectsController.updateNotes.notes")).as("edge count").hasSize(1);
        assertThat(database.counts().violations("InsectSightingCommandImpl.updateNotes.notes"))
                .as("the command was never called").isEmpty();
        assertThat(InsectsControllerTestConfig.INSECTS.insectQuery().observations().getByName(id)
                .orElseThrow().notes()).isEqualTo("old");
    }

    @Test
    void updateNotes_fromFamilyPage_redirectsBackWithNotesError_andThePageRenders() throws Exception {
        InsectObservationId id = InsectsControllerTestConfig.observed(SPECIES, ME, "old");

        mockMvc.perform(post("/insects/battus-philenor/notes")
                .param("observationId", NamedValues.value(id).toString())
                .param("notes", TOO_LONG)
                .param("returnPath", "/insects/families/papilionidae")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/families/papilionidae?error=notes"));

        mockMvc.perform(get("/insects/families/papilionidae?error=notes").requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk());
    }

    @Test
    void updateNotes_signedInNameThatIsNoName_isAFault_andNothingIsSaved() {
        InsectObservationId id = InsectsControllerTestConfig.observed(SPECIES, ME, "old");

        assertThatThrownBy(() -> mockMvc.perform(post("/insects/battus-philenor/notes")
                .param("observationId", NamedValues.value(id).toString())
                .param("notes", "new")
                .requestAttr(CURRENT_NATURALIST, "Not A Slug")))
                .hasCauseInstanceOf(InvariantViolationException.class);

        assertThat(database.counts().violations("InsectsController.updateNotes.naturalist")).hasSize(1);
        assertThat(database.counts().violationsUnder("InsectSightingCommandImpl.updateNotes"))
                .as("the command was never called").isEmpty();
        assertThat(InsectsControllerTestConfig.INSECTS.insectQuery().observations().getByName(id)
                .orElseThrow().notes()).isEqualTo("old");
    }
}
