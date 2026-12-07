package com.naturalist.arachnids;

import com.naturalist.data.NaturalistTestExtension;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A rank page's child cards show the photos of each child's whole subtree, as in insects: the crab
 * spider photographed at species shows on Araneae's Thomisidae card, Thomisidae's Misumessus card and
 * Misumessus's species card. It is not on those pages' own galleries, so it shows once.
 */
@WebMvcTest
class ArachnidsChildCardPhotosTemplateTest {

    private static final String CRAB_SPIDER_TILE = "/arachnids/images/tile/019f5f92-05e3-72ec-bc50-e6acdb7b9af4.jpg";

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {"/arachnids/orders/araneae", "/arachnids/families/thomisidae", "/arachnids/genera/misumessus"})
    void rankPage_showsTheCrabSpiderOnceOnTheChildCardAbove(String page) throws Exception {
        String html = mockMvc.perform(MockMvcRequestBuilders.get(page))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html.split(CRAB_SPIDER_TILE, -1)).hasSize(2);
        assertThat(html).contains("class=\"card-image-link\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/arachnids/orders/opiliones", "/arachnids/families/salticidae"})
    void rankPage_withoutPhotosBelow_showsNoCardImage(String page) throws Exception {
        String html = mockMvc.perform(MockMvcRequestBuilders.get(page))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).doesNotContain("card-image-link");
    }
}
