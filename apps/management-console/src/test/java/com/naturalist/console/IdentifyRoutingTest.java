package com.naturalist.console;

import com.naturalist.arachnids.ArachnidQuery;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.console.auth.NaturalistPrincipal;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectQuery;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.plants.PlantQuery;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.vision.TestVisionIdentifiers;
import com.naturalist.vision.VisionService;
import com.naturalist.vision.VisionServiceMock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
 * {@code /identify} records into the journal, end to end through the app: the shared identify page answers that the
 * request was submitted, and the background worker then runs the pipeline (name only), EOL's seed slice and the
 * receiver of the right domain, and records the naturalist's private sighting of the identified organism with the
 * photo tagged. A spider photo the model calls an insect lands as an arachnid participant (EOL places Misumena vatia
 * under Araneae in Arachnida, overruling the model's Insecta); a honey bee lands as an insect participant and a coast live oak, behind the
 * geranium bed, as a plant participant, EOL placing it under Archaeplastida. No photo reaches a public rank page. Only
 * the model is mocked, answering by the target words; the catalogue is the in-memory mock data, never the standing
 * database.
 */
@SpringBootTest(properties = "naturalist.images.root=target/identify-routing-test/images")
class IdentifyRoutingTest {

    private static final NaturalistName NATURALIST = NaturalistName.of("patrick-way");

    @TestConfiguration
    static class CataloguedVision {
        @Bean
        @Primary
        VisionService byTarget(NaturalistDatabase database) {
            return new VisionServiceMock(database);
        }
    }

    @Autowired
    WebApplicationContext context;

    @Autowired
    ArachnidQuery arachnidQuery;

    @Autowired
    InsectQuery insectQuery;

    @Autowired
    PlantQuery plantQuery;

    @Autowired
    JournalQuery journalQuery;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void identify_spiderPhoto_landsAsAnArachnidParticipant() throws Exception {
        SightingId landed = identify("spider.jpg", TestVisionIdentifiers.CrabSpider.target, "203.0.113.11");

        assertLandsAsTheOnlyParticipant(landed, "arachnids", "misumena-vatia");
        // the routing note is not shown since identification became asynchronous (pending Pat's decision on its home)
        mockMvc.perform(get("/journal/sightings/" + NamedValues.value(landed))
                .with(authentication(naturalistWithVision())))
                .andExpect(status().isOk());

        assertThat(arachnidQuery.images().forParentName(ArachnidSpeciesName.of("misumena-vatia")).stream().toList())
                .as("the photo stays in the journal: nothing reaches the public species page").isEmpty();
        assertThat(insectQuery.families().getByName(InsectFamilyName.of("thomisidae")))
                .as("EOL overruled the model's Insecta, so nothing was written to insects").isEmpty();
    }

    @Test
    void identify_beePhoto_landsAsAnInsectParticipant() throws Exception {
        long publicPhotos = insectQuery.images().forParentName(InsectSpeciesName.of("apis-mellifera")).stream()
                .count();

        SightingId landed = identify("bee.jpg", TestVisionIdentifiers.HoneyBee.target, "203.0.113.12");

        assertLandsAsTheOnlyParticipant(landed, "insects", "apis-mellifera");
        // the routing note is not shown since identification became asynchronous (pending Pat's decision on its home)
        assertThat(insectQuery.images().forParentName(InsectSpeciesName.of("apis-mellifera")).stream().count())
                .as("the photo stays in the journal: nothing reaches the public species page")
                .isEqualTo(publicPhotos);
    }

    @Test
    void identify_geraniumTarget_landsAsAPlantParticipant() throws Exception {
        SightingId landed = identify("oak.jpg", TestVisionIdentifiers.CoastLiveOak.target, "203.0.113.13");

        assertLandsAsTheOnlyParticipant(landed, "plants", "quercus-agrifolia");
        // the routing note is not shown since identification became asynchronous (pending Pat's decision on its home)
        mockMvc.perform(get("/plants/quercus-agrifolia"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("quercus-agrifolia")))
                .andExpect(content().string(not(containsString("/plants/images/"))));

        assertThat(plantQuery.images().forParentName(PlantSpeciesName.of("quercus-agrifolia")).stream().toList())
                .as("the photo stays in the journal: nothing reaches the public species page").isEmpty();
    }

    /**
     * Posts the photo from its own client address, so the app's per-client identify ceiling (two a minute) never
     * refuses one of these tests for the others' posts; the page answers that it was submitted, and the worker records
     * the sighting this answers.
     */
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
