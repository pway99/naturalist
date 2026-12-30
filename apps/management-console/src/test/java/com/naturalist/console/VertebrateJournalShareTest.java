package com.naturalist.console;

import com.naturalist.console.auth.NaturalistPrincipal;
import com.naturalist.naturalist.NaturalistName;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.annotation.DirtiesContext;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A lizard goes from a naturalist's private journal to its public page, through the app and its real security chain: the
 * species page's "Observe" opens a sighting with the lizard filled in, its photo stays private until it is shared from
 * that page and an admin approves it, and then anyone sees it there. The catalogue and the journal are the in-memory mock
 * data. {@link DirtiesContext}: the approval writes to the shared in-memory database.
 */
@SpringBootTest(properties = "naturalist.images.root=target/vertebrate-journal-share-test/images")
@DirtiesContext
class VertebrateJournalShareTest {

    private static final String SPECIES_PAGE = "/vertebrates/sceloporus-occidentalis";
    private static final String LIZARD = "vertebrates|SPECIES|sceloporus-occidentalis";
    private static final NaturalistName OWNER = NaturalistName.of("patrick-way");
    private static final Pattern PHOTO = Pattern.compile("src=\"(/photos/[0-9a-f-]{36})/tile\"");
    private static final Pattern TAGS = Pattern.compile("(/journal/sightings/[0-9a-f-]{36}/photos/([0-9a-f-]{36}))/");

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void aLizardPhoto_isPrivateUntilSharedAndApproved_thenOnThePublicPage() throws Exception {
        assertThat(page(SPECIES_PAGE, null)).contains("Observe</a>").doesNotContain("Your journal (only you see this)");
        assertThat(page("/journal/sightings/new?organism=" + LIZARD, owner()))
                .contains("value=\"" + LIZARD + "\"");

        String sighting = mockMvc.perform(multipart("/journal/sightings/new")
                .file(new MockMultipartFile("photos", "lizard.jpg", "image/jpeg", jpeg()))
                .param("observedOn", "2026-06-03T10:00").param("participantRef", LIZARD)
                .with(csrf()).with(authentication(owner())))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        String sightingPage = page(sighting, owner());
        String photo = found(PHOTO, sightingPage, 1);
        String journalPhoto = found(TAGS, sightingPage, 2);
        mockMvc.perform(post(found(TAGS, sightingPage, 1) + "/tags").param("shows", LIZARD)
                .with(csrf()).with(authentication(owner())))
                .andExpect(status().is3xxRedirection());

        assertThat(page(SPECIES_PAGE, null)).doesNotContain(photo);
        mockMvc.perform(get(photo)).andExpect(status().isNotFound());
        assertThat(page(SPECIES_PAGE, owner())).contains("Your journal (only you see this)", photo, "Share on this page");

        mockMvc.perform(post("/journal/photos/" + journalPhoto + "/share")
                .param("subject", LIZARD).param("back", SPECIES_PAGE)
                .with(csrf()).with(authentication(owner())))
                .andExpect(redirectedUrl(SPECIES_PAGE));
        assertThat(page(SPECIES_PAGE, owner())).contains("Submitted for review");
        assertThat(page(SPECIES_PAGE, null)).doesNotContain(photo);

        mockMvc.perform(post("/admin/photo-reviews/" + journalPhoto + "/approve")
                .with(csrf()).with(user("admin").roles("ADMIN")))
                .andExpect(redirectedUrl("/admin/photo-reviews"));

        assertThat(page(SPECIES_PAGE, null)).contains("<h2>Photos</h2>", "href=\"" + photo + "\" data-photo-view");
        assertThat(page("/vertebrates/genera/sceloporus", null)).contains(photo + "/tile");
        mockMvc.perform(get(photo)).andExpect(status().isOk());
    }

    /** {@code url} as {@code viewer} sees it, or as a visitor does when null. */
    private String page(String url, @Nullable Authentication viewer) throws Exception {
        return mockMvc.perform(viewer == null ? get(url) : get(url).with(authentication(viewer)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private static String found(Pattern pattern, String page, int group) {
        Matcher matcher = pattern.matcher(page);
        assertThat(matcher.find()).as("%s is on the page", pattern).isTrue();
        return matcher.group(group);
    }

    /** The naturalist who saw the lizard. */
    private static UsernamePasswordAuthenticationToken owner() {
        NaturalistPrincipal principal = new NaturalistPrincipal(OWNER, "Patrick", "gerald.durrell@naturalist.example",
                "{bcrypt}x", true, true, true);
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
