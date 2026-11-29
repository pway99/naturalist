package com.naturalist.garden;

import com.naturalist.data.NaturalistTestExtension;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

/**
 * The planted-zone pages take the zone and row as typed path variables (Spring converts them through
 * {@code NamedValueConversion}, handing each on as given). A zone or row that is not a valid slug is counted at INFO
 * and answered with the not-found page and a 404, without a lookup; a valid zone the garden does not hold is counted
 * under {@code plantedZoneFound} and answered the same way (standards B1).
 */
@WebMvcTest
class GardenNamedValueEdgeWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = GardenControllerTestConfig.DATABASE;

    private static final String NOT_A_SLUG = "Back_Yard";

    @Autowired
    MockMvc mockMvc;

    SimpleMeterRegistry meters;

    @BeforeEach
    void addMeters() {
        meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void removeMeters() {
        Metrics.removeRegistry(meters);
    }

    @Test
    void plantedZone_zoneNotASlug_isNotFound_andIsCountedAtInfo() throws Exception {
        mockMvc.perform(get("/garden/planted-zones/" + NOT_A_SLUG))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Nothing planted here")))
                .andExpect(content().string(containsString(NOT_A_SLUG)))
                .andExpect(content().string(containsString("href=\"/garden/planted-zones\"")));

        assertThat(violated("GardenController.plantedZone.zone")).isEqualTo(1.0);
        assertThat(levelOf("GardenController.plantedZone.zone")).isEqualTo("info");
        assertThat(violated("GardenController.plantedZone.plantedZoneFound")).as("no lookup ran").isZero();
    }

    @Test
    void row_rowNotASlug_isNotFound_andIsCountedAtInfo() throws Exception {
        mockMvc.perform(get("/garden/planted-zones/backyard/" + NOT_A_SLUG))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Nothing planted here")))
                .andExpect(content().string(containsString(NOT_A_SLUG)));

        assertThat(violated("GardenController.row.row")).isEqualTo(1.0);
        assertThat(levelOf("GardenController.row.row")).isEqualTo("info");
        assertThat(violated("GardenController.row.zone")).isZero();
        assertThat(violated("GardenController.row.plantedZoneFound")).as("no lookup ran").isZero();
    }

    @Test
    void plantedZone_unknownZone_isNotFound_andIsCountedAtInfo() throws Exception {
        mockMvc.perform(get("/garden/planted-zones/unobtainium-bed"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("unobtainium-bed")));

        assertThat(violated("GardenController.plantedZone.zone")).isZero();
        assertThat(violated("GardenController.plantedZone.plantedZoneFound")).isEqualTo(1.0);
        assertThat(levelOf("GardenController.plantedZone.plantedZoneFound")).isEqualTo("info");
    }

    private String levelOf(String check) {
        return meters.find("naturalist.invariant.check").tag("name", check).tag("outcome", "violated")
                .counter().getId().getTag("level");
    }

    /** Every violated check named {@code check} or nested under it ({@code check.<rule>}), summed. */
    private double violated(String check) {
        return meters.find("naturalist.invariant.check").tag("outcome", "violated").counters().stream()
                .filter(counter -> {
                    String name = String.valueOf(counter.getId().getTag("name"));
                    return name.equals(check) || name.startsWith(check + ".");
                })
                .mapToDouble(Counter::count)
                .sum();
    }
}
