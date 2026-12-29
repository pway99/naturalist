package com.naturalist.plants;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.test.observability.ObserverCount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Path variables reach the handlers as named values (Spring converts them through {@code NamedValueConversion},
 * handing each on as given). A page whose name is not a valid slug is observed, counted under the parameter's
 * name ({@code plantName}, {@code orderName}, ...) and answered 404 without calling a query; a valid name the catalog does not hold is a 404 too,
 * counted under the looked-up value's own name ({@code plant}, {@code cultivar}, ...). Both are INFO: a signal that
 * a record has not been added, not a fault to fix.
 */
@WebMvcTest
class PlantsNamedValueEdgeWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = PlantsControllerTestConfig.DATABASE;

    private static final String NOT_A_SLUG = "Aristolochia_Californica";

    @Autowired
    MockMvc mockMvc;

    @Test
    void detail_nameNotASlug_isNotFound_andIsCounted() throws Exception {
        mockMvc.perform(get("/plants/" + NOT_A_SLUG))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Not in the catalog")))
                .andExpect(content().string(containsString("href=\"/plants/species\"")));

        assertThat(database.counts().violationsUnder("PlantsController.detail.plantName")).hasSize(1);
        assertThat(database.counts().violations("PlantsController.detail.plantName")).singleElement()
                .extracting(ObserverCount::level).as("a malformed name is a signal, not a fault")
                .isEqualTo("info");
        assertThat(database.counts().violationsUnder("PlantsController.detail.plant")).as("no query ran").isEmpty();
    }

    @Test
    void detail_unknownName_isNotFound_andIsCounted() throws Exception {
        mockMvc.perform(get("/plants/unobtainium-vine"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("unobtainium-vine")));

        assertThat(database.counts().violationsUnder("PlantsController.detail.plant")).hasSize(1);
        assertThat(database.counts().violations("PlantsController.detail.plant")).singleElement()
                .extracting(ObserverCount::level).as("a plant not added yet is a signal, not a fault")
                .isEqualTo("info");
        assertThat(database.counts().violationsUnder("PlantsController.detail.plantName")).isEmpty();
    }

    @Test
    void detail_missingSpeciesOfAKnownGenus_redirectsToTheGenus() throws Exception {
        mockMvc.perform(get("/plants/aristolochia-tomentosa"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/plants/genera/aristolochia?missing=aristolochia-tomentosa"));

        assertThat(database.counts().violationsUnder("PlantsController.detail.plant")).isEmpty();
        assertThat(database.counts().violationsUnder("PlantQueryImpl.findByName.exact")).hasSize(1);
    }

    @Test
    void genusDetail_missingOfAnotherGenus_isDropped_andIsCounted() throws Exception {
        mockMvc.perform(get("/plants/genera/aristolochia").param("missing", "quercus-alba"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("No record for"))));

        assertThat(database.counts().violationsUnder("PlantsController.genusDetail.missingIsOfGenus")).hasSize(1);
        assertThat(database.counts().violations("PlantsController.genusDetail.missingIsOfGenus")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }

    @Test
    void genusDetail_missing_saysTheSpeciesIsNotAddedYet() throws Exception {
        mockMvc.perform(get("/plants/genera/aristolochia").param("missing", "aristolochia-tomentosa"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No record for")))
                .andExpect(content().string(containsString("aristolochia-tomentosa")));
    }

    @Test
    void genusDetail_missingNotASlug_isDropped() throws Exception {
        mockMvc.perform(get("/plants/genera/aristolochia").param("missing", NOT_A_SLUG))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("No record for"))));

        assertThat(database.counts().violationsUnder("PlantsController.genusDetail.missing")).hasSize(1);
        assertThat(database.counts().violations("PlantsController.genusDetail.missing")).singleElement()
                .extracting(ObserverCount::level).as("a dropped parameter is a signal, not a fault")
                .isEqualTo("info");
    }

    @Test
    void genusDetail_withoutMissing_showsNoNote() throws Exception {
        mockMvc.perform(get("/plants/genera/aristolochia"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("No record for"))));

        assertThat(database.counts().violationsUnder("PlantsController.genusDetail.missing")).isEmpty();
    }

    @Test
    void detail_knownName_rendersThePage_andCountsNothing() throws Exception {
        mockMvc.perform(get("/plants/aristolochia-californica"))
                .andExpect(status().isOk());

        assertThat(database.counts().violationsUnder("PlantsController.detail.plantName")).isEmpty();
        assertThat(database.counts().violationsUnder("PlantsController.detail.plant")).isEmpty();
    }

    @Test
    void rankPages_nameNotASlug_areNotFound_andAreCounted() throws Exception {
        assertRefused("/plants/orders/Not_An_Order", "orderDetail", "plant", "/plants/orders");
        assertRefused("/plants/families/Not_A_Family", "familyDetail", "plant", "/plants/families");
        assertRefused("/plants/genera/Not_A_Genus", "genusDetail", "plant", "/plants/orders");
    }

    @Test
    void recordPages_nameNotASlug_areNotFound_andAreCounted() throws Exception {
        assertRefused("/plants/cultivars/Not_A_Cultivar", "cultivarDetail", "cultivar", "/plants/species");
        assertRefused("/plants/lineages/Not_A_Lineage", "lineageDetail", "lineage", "/plants/species");
        assertRefused("/plants/programs/Not_A_Program", "programDetail", "program", "/plants/species");
        assertRefused("/plants/phytochemistry/Not_A_Constituent", "constituentDetail", "constituent",
                "/plants/phytochemistry");
    }

    @Test
    void everyPage_unknownName_isNotFound_andIsCounted() throws Exception {
        assertUnknown("/plants/orders/unobtainium-ales", "orderDetail", "plant");
        assertUnknown("/plants/families/unobtainium-aceae", "familyDetail", "plant");
        assertUnknown("/plants/genera/unobtainium", "genusDetail", "plant");
        assertUnknown("/plants/cultivars/unobtainium-paste", "cultivarDetail", "cultivar");
        assertUnknown("/plants/lineages/unobtainium-line", "lineageDetail", "lineage");
        assertUnknown("/plants/programs/unobtainium-program", "programDetail", "program");
        assertUnknown("/plants/phytochemistry/unobtainium-oxide", "constituentDetail", "constituent");
    }

    @Test
    void cladeDetail_unknownSlug_isNotFound_andIsCounted() throws Exception {
        mockMvc.perform(get("/plants/clades/unobtainium-clade"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("unobtainium-clade")))
                .andExpect(content().string(containsString("href=\"/plants/orders\"")));

        assertThat(database.counts().violationsUnder("PlantsController.cladeDetail.clade")).hasSize(1);
        assertThat(database.counts().violations("PlantsController.cladeDetail.clade")).singleElement()
                .extracting(ObserverCount::level).as("a stale clade link is a signal, not a fault")
                .isEqualTo("info");
    }

    @Test
    void cladeDetail_slugNotASlug_isNotFound_andIsCounted() throws Exception {
        mockMvc.perform(get("/plants/clades/Not_A_Clade"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Not_A_Clade")))
                .andExpect(content().string(containsString("href=\"/plants/orders\"")));

        assertThat(database.counts().violationsUnder("PlantsController.cladeDetail.slug")).hasSize(1);
        assertThat(database.counts().violations("PlantsController.cladeDetail.slug")).singleElement()
                .extracting(ObserverCount::level).as("a malformed slug is a signal, not a fault")
                .isEqualTo("info");
        assertThat(database.counts().violationsUnder("PlantsController.cladeDetail.clade")).as("no lookup ran").isEmpty();
    }

    @Test
    void cladeDetail_plantClade_rendersThePage_andCountsNothing() throws Exception {
        mockMvc.perform(get("/plants/clades/angiosperms"))
                .andExpect(status().isOk());

        assertThat(database.counts().violationsUnder("PlantsController.cladeDetail.clade")).isEmpty();
        assertThat(database.counts().violationsUnder("PlantsController.stepsFor.cladeViewFound")).isEmpty();
        assertThat(database.counts().violationsUnder("PlantsController.stepsFor.cladeView")).isEmpty();
    }

    @Test
    void cladeDetail_vertebrateClade_redirectsToVertebrates() throws Exception {
        mockMvc.perform(get("/plants/clades/aves"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/vertebrates/clades/aves"));
    }

    @Test
    void cladeDetail_animalClade_redirectsToInsects() throws Exception {
        mockMvc.perform(get("/plants/clades/arthropoda"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/insects/clades/arthropoda"));

        assertThat(database.counts().violationsUnder("PlantsController.cladeDetail.clade")).isEmpty();
    }

    @Test
    void cladeDetail_arachnidClade_redirectsToArachnids() throws Exception {
        mockMvc.perform(get("/plants/clades/arachnida"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/arachnids/clades/arachnida"));
    }

    private void assertRefused(String path, String endpoint, String found, String back) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("href=\"" + back + "\"")));

        assertThat(database.counts().violationsUnder("PlantsController." + endpoint + "." + endpoint.replace("Detail", "Name")))
                .as(endpoint).hasSize(1);
        assertThat(database.counts().violationsUnder("PlantsController." + endpoint + "." + found))
                .as(endpoint + ": no query ran").isEmpty();
    }

    private void assertUnknown(String path, String endpoint, String found) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isNotFound());

        assertThat(database.counts().violationsUnder("PlantsController." + endpoint + "." + found)).as(endpoint).hasSize(1);
    }
}
