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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Path variables and request parameters reach the handlers as named values (Spring converts them through
 * {@code NamedValueConversion}, handing each on as given). An endpoint observes a name that is not a valid slug,
 * or an observation id that is missing, unreadable or not a UUIDv7, counts it under its own name and says so,
 * without calling a query or command: a page answers 404 (as it does, counted, for a valid name the catalog does
 * not hold), and a post redirects with an error the target page shows. Each is counted at INFO: what the caller
 * sent, a signal of what visitors ask for, not a fault to fix (standards B1).
 */
@WebMvcTest
class InsectsNamedValueEdgeWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";

    private static final NaturalistName ME = NaturalistName.of("pat-way");

    private static final InsectSpeciesName SPECIES = InsectSpeciesName.of("battus-philenor");

    private static final String NOT_A_SLUG = "Battus_Philenor";

    @Autowired
    MockMvc mockMvc;

    @Test
    void detail_nameNotASlug_isNotFound_andIsCounted() throws Exception {
        mockMvc.perform(get("/insects/" + NOT_A_SLUG))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Not in the catalog")))
                .andExpect(content().string(containsString("href=\"/insects/species\"")));

        assertThat(database.counts().violationsUnder("InsectsController.detail.name")).hasSize(1);
        assertThat(database.counts().violations("InsectsController.detail.name")).singleElement()
                .extracting(ObserverCount::level).as("a malformed name is a signal, not a fault")
                .isEqualTo("info");
        assertThat(database.counts().violationsUnder("InsectsController.detail.nameFound")).as("no query ran").isEmpty();
    }

    @Test
    void detail_unknownName_isNotFound_andIsCounted() throws Exception {
        mockMvc.perform(get("/insects/unobtainium-moth"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("unobtainium-moth")));

        assertThat(database.counts().violationsUnder("InsectsController.detail.nameFound")).hasSize(1);
        assertThat(database.counts().violations("InsectsController.detail.nameFound")).singleElement()
                .extracting(ObserverCount::level).as("an insect not added yet is a signal, not a fault")
                .isEqualTo("info");
        assertThat(database.counts().violationsUnder("InsectsController.detail.name")).isEmpty();
        assertThat(database.counts().violationsUnder("InsectsController.speciesPage")).as("the page was never reached").isEmpty();
    }

    @Test
    void rankPages_nameNotASlug_areNotFound_andAreCounted() throws Exception {
        mockMvc.perform(get("/insects/families/Not_A_Family")).andExpect(status().isNotFound())
                .andExpect(content().string(containsString("href=\"/insects/families\"")));
        mockMvc.perform(get("/insects/orders/Not_An_Order")).andExpect(status().isNotFound())
                .andExpect(content().string(containsString("href=\"/insects/orders\"")));
        mockMvc.perform(get("/insects/genera/Not_A_Genus")).andExpect(status().isNotFound())
                .andExpect(content().string(containsString("href=\"/insects/genera\"")));
        mockMvc.perform(get("/insects/" + NOT_A_SLUG + "/life-stages")).andExpect(status().isNotFound());

        assertThat(database.counts().violationsUnder("InsectsController.familyDetail.name")).hasSize(1);
        assertThat(database.counts().violationsUnder("InsectsController.orderDetail.name")).hasSize(1);
        assertThat(database.counts().violationsUnder("InsectsController.genusDetail.name")).hasSize(1);
        assertThat(database.counts().violationsUnder("InsectsController.lifeStages.name")).hasSize(1);
        assertThat(database.counts().violations("InsectsController.familyDetail.name")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(database.counts().violations("InsectsController.orderDetail.name")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(database.counts().violations("InsectsController.genusDetail.name")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(database.counts().violations("InsectsController.lifeStages.name")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }

    @Test
    void rankPages_unknownName_areNotFound_andAreCountedAtInfo() throws Exception {
        mockMvc.perform(get("/insects/families/unobtainium-idae")).andExpect(status().isNotFound());
        mockMvc.perform(get("/insects/orders/unobtainium-optera")).andExpect(status().isNotFound());
        mockMvc.perform(get("/insects/genera/unobtainium")).andExpect(status().isNotFound());
        mockMvc.perform(get("/insects/unobtainium-moth/life-stages")).andExpect(status().isNotFound());

        for (String endpoint : new String[]{"familyDetail", "orderDetail", "genusDetail", "lifeStages"}) {
            assertThat(database.counts().violationsUnder("InsectsController." + endpoint + ".nameFound")).as(endpoint).hasSize(1);
            assertThat(database.counts().violations("InsectsController." + endpoint + ".nameFound")).singleElement()
                    .extracting(ObserverCount::level).as(endpoint).isEqualTo("info");
        }
    }

    @Test
    void rankPages_knownName_renderThePage_andCountNothing() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor")).andExpect(status().isOk());
        mockMvc.perform(get("/insects/families/papilionidae")).andExpect(status().isOk());
        mockMvc.perform(get("/insects/battus-philenor/life-stages")).andExpect(status().isOk());

        assertThat(database.counts().violationsUnder("InsectsController.detail")).isEmpty();
        assertThat(database.counts().violationsUnder("InsectsController.speciesPage")).isEmpty();
        assertThat(database.counts().violationsUnder("InsectsController.familyDetail")).isEmpty();
        assertThat(database.counts().violationsUnder("InsectsController.familyPage")).isEmpty();
        assertThat(database.counts().violationsUnder("InsectsController.lifeStages")).isEmpty();
        assertThat(database.counts().violationsUnder("InsectsController.lifeStagesPage")).isEmpty();
    }

    @Test
    void observe_nameNotASlug_redirectsToTheListWithAnError_andRecordsNothing() throws Exception {
        mockMvc.perform(post("/insects/" + NOT_A_SLUG + "/observe").requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/species?error=name"));

        assertThat(database.counts().violationsUnder("InsectsController.observe.name")).hasSize(1);
        assertThat(database.counts().violations("InsectsController.observe.name")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(database.counts().violationsUnder("InsectSightingCommandImpl.record"))
                .as("the command was never called").isEmpty();
        mockMvc.perform(get("/insects/species?error=name"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("not the name of an insect in the catalog")));
    }

    @Test
    void cladeDetail_slugNotASlug_isNotFound_andIsCounted() throws Exception {
        mockMvc.perform(get("/insects/clades/Not_A_Clade"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Not_A_Clade")))
                .andExpect(content().string(containsString("href=\"/insects/orders\"")));

        assertThat(database.counts().violationsUnder("InsectsController.cladeDetail.slug")).hasSize(1);
        assertThat(database.counts().violations("InsectsController.cladeDetail.slug")).singleElement()
                .extracting(ObserverCount::level).as("a malformed slug is a signal, not a fault")
                .isEqualTo("info");
        assertThat(database.counts().violationsUnder("InsectsController.cladeDetail.knownSlug")).as("no lookup ran").isEmpty();
    }

    @Test
    void cladeDetail_unknownSlug_isNotFound_andIsCountedAtInfo() throws Exception {
        mockMvc.perform(get("/insects/clades/unobtainium-clade"))
                .andExpect(status().isNotFound());

        assertThat(database.counts().violationsUnder("InsectsController.cladeDetail.knownSlug")).hasSize(1);
        assertThat(database.counts().violations("InsectsController.cladeDetail.knownSlug")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(database.counts().violationsUnder("InsectsController.cladeDetail.slug")).isEmpty();
    }

    @Test
    void cladeDetail_knownSlug_rendersThePage_andCountsNothing() throws Exception {
        mockMvc.perform(get("/insects/clades/holometabola")).andExpect(status().isOk());

        assertThat(database.counts().violationsUnder("InsectsController.cladeDetail")).isEmpty();
    }

    @Test
    void cladeDetail_arachnidClade_redirectsToArachnids() throws Exception {
        mockMvc.perform(get("/insects/clades/arachnida"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/arachnids/clades/arachnida"));
    }

    @Test
    void guild_unknownName_isNotFound_andIsCountedAtInfo() throws Exception {
        mockMvc.perform(get("/insects/guild/xx-not-a-guild"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("No guild named <code>xx-not-a-guild</code>")));

        assertThat(database.counts().violationsUnder("InsectsController.guild.guild")).hasSize(1);
        assertThat(database.counts().violations("InsectsController.guild.guild")).singleElement()
                .extracting(ObserverCount::level).as("a guild we lack is a signal, not a fault")
                .isEqualTo("info");
    }

    @Test
    void guild_knownName_rendersThePage_andCountsNothing() throws Exception {
        mockMvc.perform(get("/insects/guild/POLLINATOR")).andExpect(status().isOk());

        assertThat(database.counts().violationsUnder("InsectsController.guild")).isEmpty();
    }

    @Test
    void guild_lowercaseName_rendersThePage_andCountsNothing() throws Exception {
        mockMvc.perform(get("/insects/guild/pollinator")).andExpect(status().isOk());

        assertThat(database.counts().violationsUnder("InsectsController.guild")).isEmpty();
    }

    @Test
    void updateNotes_nameNotASlug_fallsBackToTheSpeciesList_andIsCounted() throws Exception {
        mockMvc.perform(post("/insects/" + NOT_A_SLUG + "/notes")
                .param("notes", "new")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/species?error=observation"));

        assertThat(database.counts().violationsUnder("InsectsController.updateNotes.name")).hasSize(1);
        assertThat(database.counts().violations("InsectsController.updateNotes.name")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }

    @Test
    void updateNotes_malformedId_redirectsBack_andIsCounted() throws Exception {
        assertIdRefused("not-a-uuid");
    }

    @Test
    void updateNotes_nonV7Id_redirectsBack_andIsCounted() throws Exception {
        assertIdRefused(UUID.nameUUIDFromBytes(new byte[]{1}).toString());
    }

    @Test
    void updateNotes_missingId_redirectsBack_andIsCounted() throws Exception {
        mockMvc.perform(post("/insects/battus-philenor/notes")
                .param("notes", "new")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/battus-philenor?error=observation"));

        assertThat(database.counts().violationsUnder("InsectsController.updateNotes.observationId")).hasSize(1);
    }

    @Test
    void updateNotes_validId_updatesTheNotes() throws Exception {
        InsectObservationId id = InsectsControllerTestConfig.INSECTS.insectCommand().sightings().record(SPECIES, ME, "old");

        mockMvc.perform(post("/insects/battus-philenor/notes")
                .param("observationId", NamedValues.value(id).toString())
                .param("notes", "new")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(redirectedUrl("/insects/battus-philenor"));

        assertThat(InsectsControllerTestConfig.INSECTS.insectQuery().observations().getByName(id)
                .orElseThrow().notes()).isEqualTo("new");
        assertThat(database.counts().violationsUnder("InsectsController.updateNotes.observationId")).isEmpty();
    }

    private void assertIdRefused(String observationId) throws Exception {
        mockMvc.perform(post("/insects/battus-philenor/notes")
                .param("observationId", observationId)
                .param("notes", "new")
                .requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/battus-philenor?error=observation"));

        assertThat(database.counts().violationsUnder("InsectsController.updateNotes.observationId")).hasSize(1);
        assertThat(database.counts().violations("InsectsController.updateNotes.observationId")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(database.counts().violationsUnder("InsectSightingCommandImpl.updateNotes"))
                .as("the command was never called").isEmpty();
    }

    @Test
    void rankPages_renderTheObservationError() throws Exception {
        mockMvc.perform(get("/insects/battus-philenor?error=observation").requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("That observation could not be found; nothing was saved.")));
        // the message sits in the photo gallery, beside the notes form it answers; the seed family has no photos
        // at its own rank, so the page only has to render with the parameter
        mockMvc.perform(get("/insects/families/papilionidae?error=observation").requestAttr(CURRENT_NATURALIST, NamedValues.value(ME)))
                .andExpect(status().isOk());
    }
}
