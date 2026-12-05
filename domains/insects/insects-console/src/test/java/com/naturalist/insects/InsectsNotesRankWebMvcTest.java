package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.test.observability.ObserverCount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The order, family, genus and species pages all post their notes to {@code /insects/{name}/notes}. The slug is
 * resolved at whatever rank holds it, and the answer is that rank's page. A slug no rank holds climbs to its parent:
 * a species binomial to its genus (the first token), counted at INFO. When nothing up to the order holds it, no note
 * is saved and the answer is the not-found page, counted at INFO (standards B1).
 */
@WebMvcTest
class InsectsNotesRankWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";

    private static final NaturalistName ME = NaturalistName.of("pat-way");

    private static final InsectSpeciesName SPECIES = InsectSpeciesName.of("battus-philenor");

    @Autowired
    MockMvc mockMvc;

    @Test
    void species_savesAndRedirectsToTheSpeciesPage() throws Exception {
        assertLandsOn("battus-philenor", "/insects/battus-philenor");
    }

    @Test
    void genus_savesAndRedirectsToTheGenusPage() throws Exception {
        assertLandsOn("battus", "/insects/genera/battus");
    }

    @Test
    void family_savesAndRedirectsToTheFamilyPage() throws Exception {
        assertLandsOn("papilionidae", "/insects/families/papilionidae");
    }

    @Test
    void order_savesAndRedirectsToTheOrderPage() throws Exception {
        assertLandsOn("lepidoptera", "/insects/orders/lepidoptera");
    }

    @Test
    void unknownSpeciesOfAKnownGenus_climbsToTheGenus_andCountsTheClimbAtInfo() throws Exception {
        InsectObservationId id = observation();

        mockMvc.perform(post("/insects/battus-unobtainium/notes")
                .param("observationId", NamedValues.value(id).toString())
                .param("notes", "new")
                .param("returnPath", "/insects/battus-unobtainium")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/genera/battus"));

        assertThat(notes(id)).isEqualTo("new");
        assertThat(database.counts().violationsUnder("InsectsController.updateNotes.nameFound")).hasSize(1);
        assertThat(database.counts().violations("InsectsController.updateNotes.nameFound")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(database.counts().violationsUnder("InsectsController.updateNotes.rankFound")).isEmpty();
    }

    @Test
    void unknownBinomialOfAnUnknownGenus_isNotFound_countedAtInfo_andSavesNothing() throws Exception {
        assertNothingHolds("unobtainium-moth");
    }

    @Test
    void unknownUninomial_isNotFound_countedAtInfo_andSavesNothing() throws Exception {
        assertNothingHolds("unobtainium");
    }

    @Test
    void nameNotASlug_isNotFound_andSavesNothing() throws Exception {
        InsectObservationId id = observation();

        mockMvc.perform(post("/insects/Battus_Philenor/notes")
                .param("observationId", NamedValues.value(id).toString())
                .param("notes", "new")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isNotFound());

        assertThat(notes(id)).isEqualTo("old");
        assertThat(database.counts().violationsUnder("InsectsController.updateNotes.name")).hasSize(1);
        assertThat(database.counts().violationsUnder("InsectsController.updateNotes.nameFound")).as("no lookup ran").isEmpty();
    }

    private void assertLandsOn(String slug, String page) throws Exception {
        InsectObservationId id = observation();

        mockMvc.perform(post("/insects/" + slug + "/notes")
                .param("observationId", NamedValues.value(id).toString())
                .param("notes", "new")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(page));

        assertThat(notes(id)).isEqualTo("new");
        assertThat(database.counts().violationsUnder("InsectsController.updateNotes")).isEmpty();
    }

    private void assertNothingHolds(String slug) throws Exception {
        InsectObservationId id = observation();

        mockMvc.perform(post("/insects/" + slug + "/notes")
                .param("observationId", NamedValues.value(id).toString())
                .param("notes", "new")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString(slug)));

        assertThat(notes(id)).as("no note saved").isEqualTo("old");
        assertThat(database.counts().violationsUnder("InsectsController.updateNotes.nameFound")).hasSize(1);
        assertThat(database.counts().violationsUnder("InsectsController.updateNotes.rankFound")).hasSize(1);
        assertThat(database.counts().violations("InsectsController.updateNotes.rankFound")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(database.counts().violationsUnder("InsectSightingCommandImpl.updateNotes"))
                .as("the command was never called").isEmpty();
    }

    private static InsectObservationId observation() {
        return InsectsControllerTestConfig.INSECTS.insectCommand().sightings().record(SPECIES, ME, "old");
    }

    private static String notes(InsectObservationId id) {
        return InsectsControllerTestConfig.INSECTS.insectQuery().observations().getByName(id).orElseThrow().notes();
    }
}
