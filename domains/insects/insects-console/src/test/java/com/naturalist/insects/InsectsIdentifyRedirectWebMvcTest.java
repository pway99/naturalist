package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.observation.test.ImageFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Identification moved to the shared {@code /identify} page: the old insects form and its post redirect there, and
 * a photo posted to the old address is never read or stored.
 */
@WebMvcTest
class InsectsIdentifyRedirectWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    @Autowired
    MockMvc mockMvc;

    @Test
    void identifyForm_redirectsToTheSharedIdentifyPage() throws Exception {
        mockMvc.perform(get("/insects/identify"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/identify"));
    }

    @Test
    void identifyPost_redirectsToTheSharedIdentifyPageAs307_andStoresNothing() throws Exception {
        List<Path> before = storedFiles();

        mockMvc.perform(multipart("/insects/identify")
                .file(new MockMultipartFile("image", "photo.jpg", "image/jpeg", ImageFixtures.decodableJpeg()))
                .requestAttr("naturalist.currentNaturalistName", "pat-way"))
                // 307, not 302: a cached form still posts its photo to /identify rather than turning into a GET
                .andExpect(status().isTemporaryRedirect())
                .andExpect(redirectedUrl("/identify"));

        assertThat(storedFiles()).isEqualTo(before);
    }

    private static List<Path> storedFiles() throws IOException {
        try (Stream<Path> walk = Files.walk(InsectsControllerTestConfig.IMAGE_ROOT)) {
            return walk.filter(Files::isRegularFile).sorted().toList();
        }
    }
}
