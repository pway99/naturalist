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
 * An arachnid page's photos are served from the one photo store: each tile links {@code /photos/{id}/tile} and opens
 * {@code /photos/{id}}, built from the image's {@code PhotoId} alone. The arachnids console serves no image of its own.
 */
@WebMvcTest
class ArachnidsImagesWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    /** The crab spider's catalogue photo in the photo store ({@code photos.json}, ownerless and public). */
    private static final String CRAB_SPIDER_PHOTO = "/photos/019b2a00-3001-7000-8000-000000003001";

    @Autowired
    MockMvc mockMvc;

    @Test
    void speciesPage_imagesServedFromPhotos() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/misumessus-oblongus"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("src=\"" + CRAB_SPIDER_PHOTO + "/tile\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"" + CRAB_SPIDER_PHOTO + "\" data-photo-view")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.not(Matchers.containsString("/arachnids/images/"))));
    }

    @Test
    void oldImageRoutes_areGone() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/images/019f5f92-05e3-72ec-bc50-e6acdb7b9af4.jpg"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/images/tile/019f5f92-05e3-72ec-bc50-e6acdb7b9af4.jpg"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }
}
