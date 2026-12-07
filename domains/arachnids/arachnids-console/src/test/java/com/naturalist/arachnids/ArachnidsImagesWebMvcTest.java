package com.naturalist.arachnids;

import com.naturalist.data.FileName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.test.ImageFixtures;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

/** Photos are served from the {@code "arachnids"} image space, and from no other domain's. */
@WebMvcTest
class ArachnidsImagesWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    /** A small JPEG the store can decode. */
    private static final byte[] TINY_JPEG = ImageFixtures.decodableJpeg();

    @Autowired
    MockMvc mockMvc;

    @Test
    void image_servesAStoredArachnidPhoto() throws Exception {
        FileName name = ArachnidsControllerTestConfig.IMAGE_STORE.store("arachnids", ImageUpload.of(TINY_JPEG));
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/images/" + NamedValues.value(name)))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().contentType("image/jpeg"))
                .andExpect(MockMvcResultMatchers.header().string("Cache-Control", Matchers.containsString("immutable")))
                .andExpect(MockMvcResultMatchers.content().bytes(TINY_JPEG));
    }

    @Test
    void image_anInsectPhotoIs404() throws Exception {
        FileName insectPhoto = ArachnidsControllerTestConfig.IMAGE_STORE.store("insects", ImageUpload.of(TINY_JPEG));
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/images/" + NamedValues.value(insectPhoto)))
                .andExpect(MockMvcResultMatchers.status().isNotFound())
                .andExpect(MockMvcResultMatchers.header().string("Cache-Control", "no-store"));
    }

    @Test
    void tile_missingIs404NoStore() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/images/tile/nope.jpg"))
                .andExpect(MockMvcResultMatchers.status().isNotFound())
                .andExpect(MockMvcResultMatchers.header().string("Cache-Control", "no-store"));
    }

    @Test
    void tile_servesTheStoredTile() throws Exception {
        FileName name = ArachnidsControllerTestConfig.IMAGE_STORE.store("arachnids", ImageUpload.of(TINY_JPEG));
        mockMvc.perform(MockMvcRequestBuilders.get("/arachnids/images/tile/" + NamedValues.value(name)))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().contentType("image/jpeg"));
    }
}
