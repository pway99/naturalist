package com.naturalist.arachnids;

import com.naturalist.data.NaturalistTestExtension;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

/**
 * The rank row starts at the kingdom, so the naturalist can browse up from it: Kingdom Animalia, Phylum Arthropoda,
 * Class Arachnida (back to the orders catalogue), then the page's own ranks.
 */
@WebMvcTest
class ArachnidsRankRowWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    @Test
    void anOrderPage_ranksRunFromTheKingdom() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/orders/araneae"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.stringContainsInOrder(
                        "data-context-row=\"ranks\"",
                        "Kingdom", "Animalia",
                        "Phylum", "Arthropoda",
                        "Class", "href=\"/arachnids/orders\">Arachnida",
                        "Order", "Araneae")));
    }

    @Test
    void aRankSegment_offersTheOtherCataloguesOfItsRank() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/orders/araneae"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.stringContainsInOrder(
                        "data-context-row=\"ranks\"",
                        "Animalia", "Other kingdom catalogues", "href=\"/plants/orders\">Plantae",
                        "Arachnida", "Other class catalogues", "href=\"/insects/orders\">Insecta")));
    }
}
