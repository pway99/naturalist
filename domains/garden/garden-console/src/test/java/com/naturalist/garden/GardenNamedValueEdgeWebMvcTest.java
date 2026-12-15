package com.naturalist.garden;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.zone.TestZoneIdentifiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * The planted-zone pages take the zone and row as typed path variables (Spring converts them through
 * {@code NamedValueConversion}, handing each on as given). A zone that is not an id, or a row that is not a valid slug,
 * is counted at INFO and answered with the not-found page and a 404, without a lookup; a valid zone the garden does not
 * hold is counted under {@code plantedZoneFound} and answered the same way (standards B1).
 */
@WebMvcTest
class GardenNamedValueEdgeWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = GardenControllerTestConfig.DATABASE;

    private static final String NOT_A_SLUG = "Back_Yard";
    private static final String BACKYARD = NamedValues.value(TestZoneIdentifiers.Zone.Backyard.id).toString();

    @Autowired
    MockMvc mockMvc;

    @Test
    void malformedZoneIdIsNotFound() throws Exception {
        mockMvc.perform(get("/garden/planted-zones/not-a-uuid"))
                .andExpect(status().isNotFound())
                .andExpect(view().name("garden/not-found"))
                .andExpect(content().string(containsString("Nothing planted here")))
                .andExpect(content().string(containsString("href=\"/garden/planted-zones\"")));

        assertThat(database.counts().violationsUnder("GardenController.plantedZone.zone")).hasSize(1);
        assertThat(database.counts().violations("GardenController.plantedZone.zone")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(database.counts().violationsUnder("GardenController.plantedZone.plantedZoneFound")).as("no lookup ran")
                .isEmpty();
    }

    @Test
    void row_rowNotASlug_isNotFound_andIsCountedAtInfo() throws Exception {
        mockMvc.perform(get("/garden/planted-zones/" + BACKYARD + "/" + NOT_A_SLUG))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Nothing planted here")))
                .andExpect(content().string(containsString(NOT_A_SLUG)));

        assertThat(database.counts().violationsUnder("GardenController.row.row")).hasSize(1);
        assertThat(database.counts().violations("GardenController.row.row")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
        assertThat(database.counts().violationsUnder("GardenController.row.zone")).isEmpty();
        assertThat(database.counts().violationsUnder("GardenController.row.plantedZoneFound")).as("no lookup ran").isEmpty();
    }

    @Test
    void plantedZone_unknownZone_isNotFound_andIsCountedAtInfo() throws Exception {
        mockMvc.perform(get("/garden/planted-zones/" + NamedValues.value(TestZoneIdentifiers.Zone.NotFound.id)))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("That planted zone is not in the garden")));

        assertThat(database.counts().violationsUnder("GardenController.plantedZone.zone")).isEmpty();
        assertThat(database.counts().violationsUnder("GardenController.plantedZone.plantedZoneFound")).hasSize(1);
        assertThat(database.counts().violations("GardenController.plantedZone.plantedZoneFound")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("info");
    }
}
