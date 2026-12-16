package com.naturalist.console;

import com.naturalist.console.auth.NaturalistPrincipal;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.vision.Image;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;
import com.naturalist.vision.VisionExchange;
import com.naturalist.vision.VisionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A photo goes from the private journal to a public organism page only through a share and an approval, end to end
 * through the app and its real security chain. Identifying a spider photo at {@code /identify} records a private
 * sighting with the arachnid as its participant; the public species page does not show the photo, and
 * {@code /photos/{id}} answers {@code 404} to another naturalist and to someone not signed in. Once its owner shares
 * it from the sighting page and the admin approves it at {@code /admin/photo-reviews}, the species page links the
 * same {@code /photos/{id}}, which anyone may now see. Only the model is faked; the catalogue and the journal are the
 * in-memory mock data, never the standing database. {@link DirtiesContext}: the approval writes to the shared
 * in-memory database.
 */
@SpringBootTest(properties = "naturalist.images.root=target/identify-share-approve-test/images")
@DirtiesContext
class IdentifyShareApproveTest {

    /** The spider called an insect: EOL's seed slice has Thomisidae, Misumena and Misumena vatia under Arachnida. */
    private static final String SPIDER = """
            {
              "outcome": "IDENTIFIED",
              "revealsAddress": false,
              "addressSeen": null,
              "kingdom": "Animalia",
              "class": "Insecta",
              "order": "Araneae",
              "family": "Thomisidae",
              "genus": "Misumena",
              "species": "Misumena vatia",
              "identifiedRank": "SPECIES",
              "commonName": "Goldenrod crab spider",
              "descriptionPreschool": "A white spider that hides on flowers.",
              "descriptionElementary": "It waits on a flower and grabs the insects that visit.",
              "descriptionSecondary": "A crab spider that ambushes pollinators and can change colour.",
              "descriptionUniversity": "A thomisid ambush predator of flower visitors.",
              "features": ["crab-like front legs"],
              "confidence": 0.9,
              "evidence": "Crab-like stance on a goldenrod head",
              "routingNote": "Spiders are arachnids, not insects: eight legs, two body parts"
            }
            """;

    private static final String SPECIES_PAGE = "/arachnids/misumena-vatia";
    private static final NaturalistName OWNER = NaturalistName.of("patrick-way");
    private static final Pattern SHARE_ACTION = Pattern.compile("action=\"(/journal/photos/([0-9a-f-]{36})/share)\"");
    private static final Pattern SHARE_SUBJECT = Pattern.compile("name=\"subject\" value=\"(arachnids\\|[^\"]+)\"");

    @TestConfiguration
    static class ScriptedVision {
        @Bean
        @Primary
        VisionService spider() {
            return (Image image, ToolSchema tool, String systemPrompt) -> new VisionExchange() {
                @Override
                public ToolResult result() {
                    return new ToolResult(tool.name(), SPIDER);
                }

                @Override
                public VisionExchange respond(String toolResultJson, ToolSchema nextTool) {
                    throw new AssertionError("the spider identification takes no follow-up turn");
                }
            };
        }
    }

    @Autowired
    WebApplicationContext context;

    @Autowired
    JournalQuery journalQuery;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void identify_spider_landsInJournalPrivately() throws Exception {
        SightingId sightingId = identifySpider("203.0.113.21");

        Sighting sighting = journalQuery.sightings().forNaturalistAndId(OWNER, sightingId).orElseThrow();
        assertThat(sighting.participants()).singleElement().satisfies(participant -> {
            assertThat(participant.subject().domain().value()).isEqualTo("arachnids");
            assertThat(NamedValues.value(participant.subject().name())).isEqualTo("misumena-vatia");
        });
        String photo = "/photos/" + photoOf(sightingId).photo().value();

        mockMvc.perform(get(SPECIES_PAGE))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(photo))));
        mockMvc.perform(get(photo).with(authentication(signedIn("delia-durrell", "Delia"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(photo))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(photo).with(authentication(owner())))
                .andExpect(status().isOk());
    }

    @Test
    void share_approved_photoOnSpeciesPage() throws Exception {
        SightingId sightingId = identifySpider("203.0.113.22");
        SightingPhoto journalPhoto = photoOf(sightingId);
        String photo = "/photos/" + journalPhoto.photo().value();
        String sightingPage = "/journal/sightings/" + sightingId.value();

        String page = mockMvc.perform(get(sightingPage).with(authentication(owner())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Share on the")))
                .andReturn().getResponse().getContentAsString();
        Matcher action = SHARE_ACTION.matcher(page);
        Matcher subject = SHARE_SUBJECT.matcher(page);
        assertThat(action.find()).as("the sighting page offers to share its photo").isTrue();
        assertThat(subject.find()).as("on the arachnid's page").isTrue();
        assertThat(action.group(2)).isEqualTo(NamedValues.value(journalPhoto.id()).toString());

        mockMvc.perform(post(action.group(1))
                        .param("subject", subject.group(1))
                        .param("back", sightingPage)
                        .with(csrf())
                        .with(authentication(owner())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(sightingPage));
        mockMvc.perform(get(sightingPage).with(authentication(owner())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Submitted for review")));
        mockMvc.perform(get(SPECIES_PAGE))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(photo))));

        mockMvc.perform(post("/admin/photo-reviews/" + action.group(2) + "/approve")
                        .with(csrf())
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/photo-reviews"));

        mockMvc.perform(get(SPECIES_PAGE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(photo)));
        mockMvc.perform(get(photo))
                .andExpect(status().isOk());
        assertThat(photoOf(sightingId).photo()).as("the species page shows the journal's own stored photo")
                .isEqualTo(journalPhoto.photo());
        mockMvc.perform(get(sightingPage).with(authentication(owner())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Shared")));
    }

    /**
     * Identifies the spider photo at {@code /identify} from its own client address, so the per-client identify ceiling
     * never refuses one test for the other's post; answers the sighting it recorded.
     */
    private SightingId identifySpider(String client) throws Exception {
        MockMultipartFile image = new MockMultipartFile("image", "spider.jpg", "image/jpeg", jpeg());
        MvcResult landed = mockMvc.perform(multipart("/identify").file(image)
                        .param("target", "the white spider on the goldenrod")
                        .with(request -> {
                            request.setRemoteAddr(client);
                            return request;
                        })
                        .with(csrf())
                        .with(authentication(owner())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/journal/sightings/*"))
                .andReturn();
        String url = landed.getResponse().getRedirectedUrl();
        return SightingId.of(UUID.fromString(url.substring("/journal/sightings/".length())));
    }

    /** The sighting's one photo, kept in the journal. */
    private SightingPhoto photoOf(SightingId sightingId) {
        return journalQuery.photos().forSightings(Set.of(sightingId)).stream().findFirst().orElseThrow();
    }

    /** The photo's owner, who may identify. */
    private static UsernamePasswordAuthenticationToken owner() {
        NaturalistPrincipal principal = new NaturalistPrincipal(OWNER, "Patrick", "gerald.durrell@naturalist.example",
                "{bcrypt}x", true, true, true);
        return new UsernamePasswordAuthenticationToken(principal, "n/a", principal.getAuthorities());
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
