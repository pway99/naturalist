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
 * The order page states no hunting strategy (an order spans too many), lists its families, and places the
 * order in Arachnida on the tree of life.
 */
@WebMvcTest
class ArachnidsOrderDetailTemplateTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    @Test
    void orderPage_listsFamiliesAndStatesNoHuntingStrategy() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/orders/araneae"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("Araneae")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/families/thomisidae\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/clades/arachnida\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.not(Matchers.containsString("Hunting strategy"))));
    }

    @Test
    void orderList_linksTheOrder() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/orders"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/orders/araneae\"")));
    }

    @Test
    void arachnidaCladePage_listsTheOrdersPlacedInIt() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/clades/arachnida"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("no antennae")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"/arachnids/orders/araneae\"")));
    }

    @Test
    void anInsectClade_redirectsToTheInsectsConsole() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/clades/insecta"))
                .andExpect(MockMvcResultMatchers.status().is3xxRedirection())
                .andExpect(MockMvcResultMatchers.redirectedUrl("/insects/clades/insecta"));
    }

    @Test
    void unknownOrder_isTheNotFoundPage() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/orders/no-such-order"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }
}
