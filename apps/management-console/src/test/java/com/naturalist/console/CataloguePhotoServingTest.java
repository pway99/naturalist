package com.naturalist.console;

import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * An organism catalogue image lives in the one photo store, end to end through the app: the insect species page links
 * its photo at {@code /photos/{id}} and its tile at {@code /photos/{id}/tile}, built from the image's {@code PhotoId},
 * and that route serves the ownerless public catalogue photo to someone not signed in, cached publicly and immutably for
 * a year.
 * The seed file is put where the seeder puts it, in the store's {@code photos} space under the name its photo row
 * records, and tiled as the seeder's conform does. The catalogue is the in-memory mock data, never the standing
 * database.
 */
@SpringBootTest(properties = "naturalist.images.root=" + CataloguePhotoServingTest.ROOT)
class CataloguePhotoServingTest {

    static final String ROOT = "target/catalogue-photo-serving-test/images";

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeAll
    static void seedThePipevinePhoto() throws IOException {
        Path photos = Path.of(ROOT).resolve("photos");
        Files.createDirectories(photos);
        try (InputStream seed = CataloguePhotoServingTest.class.getClassLoader()
                     .getResourceAsStream("insects/images/pipevine-swallow-tail.jpg")) {
            assertThat(seed).as("the pipevine seed photo ships on the classpath").isNotNull();
            Files.copy(seed, photos.resolve("pipevine-swallow-tail.jpg"), StandardCopyOption.REPLACE_EXISTING);
        }
        new FilesystemImageStore(Path.of(ROOT), Resilience.noOp()).conform("photos");
    }

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void speciesPage_imagesServedFromPhotos() throws Exception {
        String page = mockMvc.perform(get("/insects/battus-philenor"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(page).doesNotContain("/insects/images/");
        Matcher tile = Pattern.compile("src=\"(/photos/[0-9a-f-]{36})/tile\"").matcher(page);
        assertThat(tile.find()).as("the species page shows its photo from the photo store").isTrue();
        String photo = tile.group(1);
        assertThat(photo).isEqualTo("/photos/019b2a00-0003-7000-8000-000000000003");

        mockMvc.perform(get(photo))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("image/")))
                .andExpect(header().string("Cache-Control", containsString("max-age=31536000")))
                .andExpect(header().string("Cache-Control", containsString("immutable")))
                .andExpect(header().string("Cache-Control", containsString("public")));
        mockMvc.perform(get(photo + "/tile"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("public")));
        mockMvc.perform(get("/insects/images/pipevine-swallow-tail.jpg"))
                .andExpect(status().isNotFound());
    }
}
