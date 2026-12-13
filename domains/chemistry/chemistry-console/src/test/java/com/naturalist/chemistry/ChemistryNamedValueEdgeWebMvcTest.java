package com.naturalist.chemistry;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.test.observability.ObserverCount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The detail pages take their name as a typed path variable (Spring converts it through {@code NamedValueConversion},
 * handing it on as given). A name that is not a valid slug is counted at INFO under the endpoint's {@code name} and
 * answered with the not-found page and a 404, without a lookup; a valid name the catalog does not hold is counted
 * under {@code nameFound} and answered the same way (standards B1).
 */
@WebMvcTest
class ChemistryNamedValueEdgeWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ChemistryControllerTestConfig.DATABASE;

    private static final String NOT_A_SLUG = "Calcium_Sulfate";

    @Autowired
    MockMvc mockMvc;

    @Test
    void detailPages_nameNotASlug_areNotFound_andAreCountedAtInfo() throws Exception {
        mockMvc.perform(get("/chemistry/" + NOT_A_SLUG))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Not in the catalog")))
                .andExpect(content().string(containsString(NOT_A_SLUG)))
                .andExpect(content().string(containsString("href=\"/chemistry\"")));
        mockMvc.perform(get("/chemistry/elements/" + NOT_A_SLUG))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("href=\"/chemistry/elements\"")));
        mockMvc.perform(get("/chemistry/products/" + NOT_A_SLUG))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("href=\"/chemistry/products\"")));
        mockMvc.perform(get("/chemistry/" + NOT_A_SLUG + "/depiction.svg"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/chemistry/" + NOT_A_SLUG + "/structure.sdf"))
                .andExpect(status().isNotFound());

        for (String endpoint : List.of("detail", "elementDetail", "productDetail", "depiction", "structure")) {
            assertThat(database.counts().violationsUnder("ChemistryController." + endpoint + ".name")).as(endpoint).hasSize(1);
            assertThat(database.counts().violations("ChemistryController." + endpoint + ".name")).as(endpoint).singleElement()
                    .extracting(ObserverCount::level).isEqualTo("info");
            assertThat(database.counts().violationsUnder("ChemistryController." + endpoint + ".nameFound")).as("no lookup ran")
                    .isEmpty();
        }
    }

    @Test
    void detailPages_unknownName_areNotFound_andAreCountedAtInfo() throws Exception {
        mockMvc.perform(get("/chemistry/unobtainium-oxide")).andExpect(status().isNotFound());
        mockMvc.perform(get("/chemistry/elements/unobtainium")).andExpect(status().isNotFound());
        mockMvc.perform(get("/chemistry/products/unobtainium-blend")).andExpect(status().isNotFound());

        for (String endpoint : List.of("detail", "elementDetail", "productDetail")) {
            assertThat(database.counts().violationsUnder("ChemistryController." + endpoint + ".name")).as(endpoint).isEmpty();
            assertThat(database.counts().violationsUnder("ChemistryController." + endpoint + ".nameFound")).as(endpoint)
                    .hasSize(1);
            assertThat(database.counts().violations("ChemistryController." + endpoint + ".nameFound")).as(endpoint)
                    .singleElement().extracting(ObserverCount::level).isEqualTo("info");
        }
    }
}
