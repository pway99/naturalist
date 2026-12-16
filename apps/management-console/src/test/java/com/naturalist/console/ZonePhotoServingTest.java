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
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A zone's gallery photos are as visible as the zone, end to end through the app. A zone shared with everyone shows its
 * gallery to a visitor, served from {@code /photos/{id}}: a photo added before it was shared and one added after.
 * Once the owner makes it private again, the visitor gets {@code 404} for every one of them and the owner is still
 * served. The zones are the in-memory mock data, never the standing database; each test leaves Delia's pond private,
 * as the fixture has it.
 */
@SpringBootTest(properties = "naturalist.images.root=target/zone-photo-serving-test/images")
class ZonePhotoServingTest {

    /** Delia's fixture pond, private to her. */
    private static final String DELIAS_POND = "/zones/019b1beb-d903-7c4a-9f21-6b0e3d5a7c12";

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void photo_ofASharedZone_isServedToAVisitor() throws Exception {
        try {
            addPhoto("2026-05-01");
            share("EVERYONE");
            addPhoto("2026-05-02");

            List<String> photos = galleryAsPatrickSeesIt();
            assertThat(photos).as("the visitor sees both photos of the shared gallery, before and after sharing")
                    .hasSizeGreaterThanOrEqualTo(2);
            for (String photo : photos) {
                mockMvc.perform(get(photo).with(authentication(patrick()))).andExpect(status().isOk());
                mockMvc.perform(get(photo + "/tile").with(authentication(patrick()))).andExpect(status().isOk());
                // GET /photos/** is open and the photo is public: someone not signed in is served it too
                mockMvc.perform(get(photo)).andExpect(status().isOk());
                mockMvc.perform(get(photo + "/tile")).andExpect(status().isOk());
            }
        } finally {
            share("PRIVATE");
        }
    }

    @Test
    void photo_ofAZoneMadePrivateAgain_is404ForAVisitor_andStillServedToItsOwner() throws Exception {
        List<String> photos;
        try {
            share("EVERYONE");
            addPhoto("2026-05-03");
            photos = galleryAsPatrickSeesIt();
            assertThat(photos).isNotEmpty();
        } finally {
            share("PRIVATE");
        }

        for (String photo : photos) {
            mockMvc.perform(get(photo).with(authentication(patrick()))).andExpect(status().isNotFound());
            mockMvc.perform(get(photo + "/tile").with(authentication(patrick()))).andExpect(status().isNotFound());
            mockMvc.perform(get(photo + "/tile")).andExpect(status().isNotFound());
            mockMvc.perform(get(photo + "/tile").with(authentication(delia()))).andExpect(status().isOk());
        }
    }

    /** The photos the pond's page shows Patrick, a visitor, by their {@code /photos/{id}} path. */
    private List<String> galleryAsPatrickSeesIt() throws Exception {
        String page = mockMvc.perform(get(DELIAS_POND).with(authentication(patrick())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> photos = new ArrayList<>();
        Matcher tile = Pattern.compile("<img src=\"(/photos/[0-9a-f-]{36})/tile\"").matcher(page);
        while (tile.find()) {
            photos.add(tile.group(1));
        }
        return photos;
    }

    private void addPhoto(String takenOn) throws Exception {
        mockMvc.perform(multipart(DELIAS_POND + "/photos")
                        .file(new MockMultipartFile("photos", "pond.jpg", "image/jpeg", jpeg()))
                        .param("takenOn", takenOn)
                        .with(csrf())
                        .with(authentication(delia())))
                .andExpect(status().is3xxRedirection());
    }

    private void share(String sharing) throws Exception {
        mockMvc.perform(post(DELIAS_POND + "/sharing").param("sharing", sharing)
                        .with(csrf())
                        .with(authentication(delia())))
                .andExpect(status().is3xxRedirection());
    }

    private static UsernamePasswordAuthenticationToken patrick() {
        return signedIn("patrick-way", "Patrick");
    }

    private static UsernamePasswordAuthenticationToken delia() {
        return signedIn("delia-durrell", "Delia");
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
