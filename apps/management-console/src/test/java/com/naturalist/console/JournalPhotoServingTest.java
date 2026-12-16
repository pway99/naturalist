package com.naturalist.console;

import com.naturalist.console.auth.NaturalistPrincipal;
import com.naturalist.naturalist.NaturalistName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A journal photo lives in the one photo store, end to end through the app: a photo added to a sighting is stored once
 * in the photos domain, the sighting page shows it from {@code /photos/{id}}, and that route serves it to its owner
 * alone. Another naturalist and someone not signed in get the same {@code 404} as a photo that does not exist. The
 * journal is the in-memory mock data, never the standing database.
 */
@SpringBootTest(properties = "naturalist.images.root=target/journal-photo-serving-test/images")
class JournalPhotoServingTest {

    /** Patrick's fixture sighting of honey bees on borage, which has no photo of its own. */
    private static final String BEE_ON_BORAGE = "/journal/sightings/026ec000-0002-7000-8000-ec0100000002";

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void journalPhoto_servedFromPhotos_ownerOnly() throws Exception {
        mockMvc.perform(multipart(BEE_ON_BORAGE + "/photos")
                        .file(new MockMultipartFile("image", "bee.jpg", "image/jpeg", jpeg()))
                        .with(csrf())
                        .with(authentication(signedIn("patrick-way", "Patrick"))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(BEE_ON_BORAGE));

        String page = mockMvc.perform(get(BEE_ON_BORAGE).with(authentication(signedIn("patrick-way", "Patrick"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Matcher tile = Pattern.compile("<img src=\"(/photos/[0-9a-f-]{36})/tile\"").matcher(page);
        assertThat(tile.find()).as("the sighting page shows its photo from the photo store").isTrue();
        String photo = tile.group(1);

        mockMvc.perform(get(photo).with(authentication(signedIn("patrick-way", "Patrick"))))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("image/")))
                .andExpect(header().string("Cache-Control", containsString("private")));
        mockMvc.perform(get(photo + "/tile").with(authentication(signedIn("patrick-way", "Patrick"))))
                .andExpect(status().isOk());
        mockMvc.perform(get(photo).with(authentication(signedIn("delia-durrell", "Delia"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(photo + "/tile").with(authentication(signedIn("delia-durrell", "Delia"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(photo))
                .andExpect(status().isNotFound());
    }

    private static UsernamePasswordAuthenticationToken signedIn(String name, String handle) {
        NaturalistPrincipal principal = new NaturalistPrincipal(NaturalistName.of(name), handle,
                name + "@naturalist.example", "{bcrypt}x", false, true, true);
        return new UsernamePasswordAuthenticationToken(principal, "n/a", principal.getAuthorities());
    }

    /** A small real JPEG, so the image store can decode, scale and tile it. */
    private static byte[] jpeg() throws IOException {
        BufferedImage image = new BufferedImage(32, 24, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }
}
