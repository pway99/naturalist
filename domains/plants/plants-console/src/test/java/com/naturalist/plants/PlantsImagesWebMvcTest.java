package com.naturalist.plants;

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
 * A plant page's photos are served from the one photo store: each tile links {@code /photos/{id}/tile} and opens
 * {@code /photos/{id}}, built from the image's {@code PhotoId} alone. The plants console serves no image of its own.
 */
@WebMvcTest
class PlantsImagesWebMvcTest {
    @RegisterExtension
    static final NaturalistTestExtension database = PlantsControllerTestConfig.DATABASE;

    /** The first California pipevine catalogue photo in the photo store ({@code photos.json}, ownerless and public). */
    private static final String PIPEVINE_PHOTO = "/photos/019b2a00-2001-7000-8000-000000002001";

    @Autowired
    MockMvc mockMvc;

    @Test
    void speciesPage_imagesServedFromPhotos() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/plants/aristolochia-californica"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("src=\"" + PIPEVINE_PHOTO + "/tile\"")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("/images/photo-not-found.svg")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("href=\"" + PIPEVINE_PHOTO + "\" data-photo-view")))
                .andExpect(MockMvcResultMatchers.content().string(Matchers.not(Matchers.containsString("/plants/images/"))));
    }

    @Test
    void oldImageRoutes_areGone() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/plants/images/IMG_9313.jpg"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
        mockMvc.perform(MockMvcRequestBuilders.get("/plants/images/tile/IMG_9313.jpg"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }
}
