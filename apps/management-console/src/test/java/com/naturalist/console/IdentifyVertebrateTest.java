package com.naturalist.console;

import com.naturalist.vertebrates.VertebrateGroup;
import com.naturalist.vertebrates.VertebrateOrderName;
import com.naturalist.vertebrates.VertebrateQuery;
import com.naturalist.catalog.EntityRef;
import com.naturalist.console.auth.NaturalistPrincipal;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.vision.VisionService;
import com.naturalist.vision.VisionServiceMock;
import org.springframework.boot.test.context.SpringBootTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A photo of a bird the catalogue does not hold, through {@code /identify} and the background worker: EOL places it, the
 * vertebrates receiver catalogues its order, family and genus, and it lands in the naturalist's journal. Apart from
 * {@link IdentifyRoutingTest} because one app identifies three photos a minute, which that class spends.
 */
@SpringBootTest(properties = "naturalist.images.root=target/identify-vertebrate-test/images")
class IdentifyVertebrateTest {

    private static final NaturalistName NATURALIST = NaturalistName.of("patrick-way");

    private static final String GANNET = "the white bird diving off the pier";

    /** A gannet known to its genus: EOL's test hierarchy holds it whole, and the catalogue none of it. */
    private static final String GANNET_REPLY = """
            {"outcome": "IDENTIFIED", "revealsAddress": false, "kingdom": "Animalia", "class": "Aves",
             "order": "Suliformes", "family": "Sulidae", "genus": "Morus", "species": null, "identifiedRank": "GENUS",
             "commonName": "Gannet", "confidence": 0.95, "evidence": "Black wing tips and a yellow head"}
            """;

    @TestConfiguration
    static class CataloguedVision {
        @Bean
        @Primary
        VisionService byTarget(NaturalistDatabase database) {
            return new VisionServiceMock(database).answerWhen(GANNET, GANNET_REPLY);
        }
    }

    @Autowired
    WebApplicationContext context;

    @Autowired
    VertebrateQuery vertebrateQuery;

    @Autowired
    JournalQuery journalQuery;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    /** A bird goes to the birds, not to the mulberry that shares its name, and its order says it is one. */
    @Test
    void identify_birdPhoto_landsAsAVertebrateParticipant() throws Exception {
        SightingId landed = identify("gannet.jpg", GANNET, "203.0.113.14");

        assertLandsAsTheOnlyParticipant(landed, "vertebrates", "morus");
        assertThat(vertebrateQuery.orders().getByName(VertebrateOrderName.of("suliformes")).orElseThrow().group())
                .isEqualTo(VertebrateGroup.BIRD);
        mockMvc.perform(get("/birds"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Suliformes")));
        mockMvc.perform(get("/vertebrates/genera/morus"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<h2>Photos</h2>"))));
    }

    /** Posts the photo and answers the sighting the worker records for it. */
    private SightingId identify(String fileName, String target, String client) throws Exception {
        MockMultipartFile photo = new MockMultipartFile("image", fileName, "image/jpeg", jpeg());
        Set<SightingId> before = IdentifiedSightings.of(journalQuery, NATURALIST);
        mockMvc.perform(multipart("/identify").file(photo)
                .param("target", target)
                .with(request -> {
                    request.setRemoteAddr(client);
                    return request;
                })
                .with(csrf())
                .with(authentication(naturalistWithVision())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/journal"))
                .andExpect(flash().attribute("submitted", true));
        return IdentifiedSightings.recordedSince(journalQuery, NATURALIST, before);
    }

    /** The recorded sighting holds the identified organism alone, and its photo shows it. */
    private void assertLandsAsTheOnlyParticipant(SightingId id, String domain, String name) {
        Sighting sighting = journalQuery.sightings().forNaturalistAndId(NATURALIST, id).orElseThrow();
        assertThat(sighting.participants()).singleElement().satisfies(participant -> {
            assertThat(participant.subject().domain().value()).isEqualTo(domain);
            assertThat(NamedValues.value(participant.subject().name())).isEqualTo(name);
        });
        assertThat(sighting.identification()).as("the sighting carries the model's identification").isNotNull();
        EntityRef identified = sighting.participants().getFirst().subject();
        List<SightingPhoto> photos = journalQuery.photos().forSightings(Set.of(id)).stream().toList();
        assertThat(photos).as("the photo is kept privately, tagged with the identified organism").singleElement()
                .satisfies(photo -> assertThat(photo.shows()).containsExactly(identified));
    }

    private static UsernamePasswordAuthenticationToken naturalistWithVision() {
        NaturalistPrincipal principal = new NaturalistPrincipal(NaturalistName.of("patrick-way"), "Patrick",
                "gerald.durrell@naturalist.example", "{bcrypt}x", true, true, true);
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
