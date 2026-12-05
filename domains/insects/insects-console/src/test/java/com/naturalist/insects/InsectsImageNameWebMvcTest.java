package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A photo or tile name with a directory part names no stored photo: the endpoint answers an uncached 404 and counts
 * the refusal itself, before the image store is asked (B1, terminate at the edge). A valid name the store does not
 * hold is a 404 too, counted as {@code found}: a broken link of ours or someone probing names.
 */
@WebMvcTest
class InsectsImageNameWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    @Test
    void image_nameWithParentReference_is404NoStore_countedAtTheEdge() throws Exception {
        mockMvc.perform(get("/insects/images/{filename}", "..secret.jpg"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"));

        assertThat(database.counts().violations("InsectsController.serve.filename")).as("edge count").hasSize(1);
        assertThat(database.counts().violations("FilesystemImageStore.read.name")).as("the store was never asked").isEmpty();
    }

    @Test
    void tile_nameWithBackslash_is404NoStore_countedAtTheEdge() throws Exception {
        mockMvc.perform(get("/insects/images/tile/{filename}", "sub\\b.jpg"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"));

        assertThat(database.counts().violations("InsectsController.serve.filename")).as("edge count").hasSize(1);
        assertThat(database.counts().violations("FilesystemImageStore.read.name")).as("the store was never asked").isEmpty();
    }

    @Test
    void image_missing_is404NoStore_countedAsNotFound() throws Exception {
        mockMvc.perform(get("/insects/images/{filename}", "nope.jpg"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"));

        assertThat(database.counts().violations("InsectsController.serve.found")).as("missing count").hasSize(1);
    }
}
